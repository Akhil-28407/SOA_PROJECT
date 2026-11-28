package com.civicvote.auth.service;

import com.civicvote.auth.dto.UserResponse;
import com.civicvote.auth.entity.Role;
import com.civicvote.auth.entity.User;
import com.civicvote.auth.exception.BusinessRuleException;
import com.civicvote.auth.exception.ResourceNotFoundException;
import com.civicvote.auth.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("User Service — admin user management guard rails")
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;

    @InjectMocks private UserService userService;

    private User user(long id, Role role) {
        User u = new User("user" + id, "user" + id + "@x.com", "$hash", role);
        u.setId(id);
        return u;
    }

    @Test
    @DisplayName("Admin can promote a voter to ADMIN")
    void promoteVoter() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(user(2L, Role.VOTER)));
        UserResponse response = userService.updateRole(2L, Role.ADMIN, 1L);
        assertEquals("ADMIN", response.getRole());
    }

    @Test
    @DisplayName("Admin cannot remove their own ADMIN role")
    void cannotDemoteSelf() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, Role.ADMIN)));
        assertThrows(BusinessRuleException.class, () -> userService.updateRole(1L, Role.VOTER, 1L));
    }

    @Test
    @DisplayName("The last active ADMIN cannot be demoted, disabled or deleted")
    void lastAdminProtected() {
        when(userRepository.findById(9L)).thenReturn(Optional.of(user(9L, Role.ADMIN)));
        when(userRepository.countByRoleAndEnabledTrue(Role.ADMIN)).thenReturn(1L);

        assertThrows(BusinessRuleException.class, () -> userService.updateRole(9L, Role.VOTER, 1L));
        assertThrows(BusinessRuleException.class, () -> userService.updateStatus(9L, false, 1L));
        assertThrows(BusinessRuleException.class, () -> userService.deleteUser(9L, 1L));
        verify(userRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Admin cannot delete their own account")
    void cannotDeleteSelf() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, Role.ADMIN)));
        assertThrows(BusinessRuleException.class, () -> userService.deleteUser(1L, 1L));
    }

    @Test
    @DisplayName("Deleting a voter succeeds")
    void deleteVoter() {
        User voter = user(3L, Role.VOTER);
        when(userRepository.findById(3L)).thenReturn(Optional.of(voter));
        userService.deleteUser(3L, 1L);
        verify(userRepository).delete(voter);
    }

    @Test
    @DisplayName("Unknown user id -> 404")
    void unknownUser() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> userService.getUser(99L));
    }
}
