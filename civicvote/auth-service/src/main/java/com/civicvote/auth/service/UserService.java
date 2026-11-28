package com.civicvote.auth.service;

import com.civicvote.auth.dto.ChangePasswordRequest;
import com.civicvote.auth.dto.CreateUserRequest;
import com.civicvote.auth.dto.PageResponse;
import com.civicvote.auth.dto.UserResponse;
import com.civicvote.auth.entity.Role;
import com.civicvote.auth.entity.User;
import com.civicvote.auth.exception.BusinessRuleException;
import com.civicvote.auth.exception.DuplicateResourceException;
import com.civicvote.auth.exception.InvalidCredentialsException;
import com.civicvote.auth.exception.ResourceNotFoundException;
import com.civicvote.auth.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin user management (full CRUD) + self-service password change.
 * Guard rails: an admin cannot demote/disable/delete themself, and the last admin can never be removed.
 */
@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public PageResponse<UserResponse> listUsers(Role role, String search, Pageable pageable) {
        Page<User> page;
        if (search != null && !search.isBlank()) {
            page = userRepository.search(search.trim(), pageable);
        } else if (role != null) {
            page = userRepository.findByRole(role, pageable);
        } else {
            page = userRepository.findAll(pageable);
        }
        return PageResponse.from(page.map(UserResponse::from));
    }

    public UserResponse getUser(Long id) {
        return UserResponse.from(findUser(id));
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("Email already registered: " + email);
        }
        if (userRepository.existsByUsernameIgnoreCase(request.getUsername())) {
            throw new DuplicateResourceException("Username already taken: " + request.getUsername());
        }
        User user = new User(request.getUsername(), email,
                passwordEncoder.encode(request.getPassword()), request.getRole());
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public UserResponse updateRole(Long id, Role newRole, Long actingAdminId) {
        User user = findUser(id);
        if (user.getId().equals(actingAdminId) && newRole != Role.ADMIN) {
            throw new BusinessRuleException("You cannot remove your own ADMIN role");
        }
        if (user.getRole() == Role.ADMIN && newRole != Role.ADMIN) {
            ensureNotLastActiveAdmin(user);
        }
        user.setRole(newRole);   // dirty checking: UPDATE issued automatically at commit
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateStatus(Long id, boolean enabled, Long actingAdminId) {
        User user = findUser(id);
        if (user.getId().equals(actingAdminId) && !enabled) {
            throw new BusinessRuleException("You cannot disable your own account");
        }
        if (!enabled && user.getRole() == Role.ADMIN) {
            ensureNotLastActiveAdmin(user);
        }
        user.setEnabled(enabled);
        return UserResponse.from(user);
    }

    @Transactional
    public void deleteUser(Long id, Long actingAdminId) {
        User user = findUser(id);
        if (user.getId().equals(actingAdminId)) {
            throw new BusinessRuleException("You cannot delete your own account");
        }
        if (user.getRole() == Role.ADMIN) {
            ensureNotLastActiveAdmin(user);
        }
        userRepository.delete(user);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = findUser(userId);
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new InvalidCredentialsException("Current password is incorrect");
        }
        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new BusinessRuleException("New password must be different from the current password");
        }
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
    }

    private User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    /** Rejects removing/demoting/disabling the only remaining ENABLED admin. */
    private void ensureNotLastActiveAdmin(User admin) {
        if (admin.isEnabled() && userRepository.countByRoleAndEnabledTrue(Role.ADMIN) <= 1) {
            throw new BusinessRuleException("Operation rejected: the system must keep at least one active ADMIN");
        }
    }
}
