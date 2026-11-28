package com.civicvote.auth.controller;

import com.civicvote.auth.TestJwt;
import com.civicvote.auth.config.SecurityConfig;
import com.civicvote.auth.dto.PageResponse;
import com.civicvote.auth.dto.UserResponse;
import com.civicvote.auth.entity.Role;
import com.civicvote.auth.entity.User;
import com.civicvote.auth.exception.GlobalExceptionHandler;
import com.civicvote.auth.security.JwtAuthenticationFilter;
import com.civicvote.auth.security.JwtUtil;
import com.civicvote.auth.security.RestSecurityHandlers;
import com.civicvote.auth.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UserController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtUtil.class,
        RestSecurityHandlers.class, GlobalExceptionHandler.class})
@DisplayName("User Controller — role-based authorization")
class UserControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private UserService userService;

    private UserResponse sample(long id, Role role) {
        User u = new User("user" + id, "user" + id + "@x.com", "$h", role);
        u.setId(id);
        return UserResponse.from(u);
    }

    @Test
    @DisplayName("[200] ADMIN can list users (paged)")
    void list_AsAdmin() throws Exception {
        when(userService.listUsers(any(), any(), any()))
                .thenReturn(PageResponse.from(new PageImpl<>(List.of(sample(2L, Role.VOTER)))));

        mockMvc.perform(get("/users").header("Authorization", TestJwt.bearer(1L, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].userId").value(2))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    @DisplayName("[403] VOTER cannot list users")
    void list_AsVoter_Forbidden() throws Exception {
        mockMvc.perform(get("/users").header("Authorization", TestJwt.bearer(2L, "VOTER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }

    @Test
    @DisplayName("[401] No token")
    void list_NoToken_Unauthorized() throws Exception {
        mockMvc.perform(get("/users")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("[200] VOTER can read their OWN profile")
    void getOwnProfile() throws Exception {
        when(userService.getUser(2L)).thenReturn(sample(2L, Role.VOTER));
        mockMvc.perform(get("/users/2").header("Authorization", TestJwt.bearer(2L, "VOTER")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("[403] VOTER cannot read SOMEONE ELSE's profile")
    void getOtherProfile_Forbidden() throws Exception {
        mockMvc.perform(get("/users/3").header("Authorization", TestJwt.bearer(2L, "VOTER")))
                .andExpect(status().isForbidden());
        verify(userService, never()).getUser(any());
    }

    @Test
    @DisplayName("[200] ADMIN changes a user's role via PATCH")
    void patchRole_AsAdmin() throws Exception {
        when(userService.updateRole(eq(2L), eq(Role.ADMIN), eq(1L))).thenReturn(sample(2L, Role.ADMIN));
        mockMvc.perform(patch("/users/2/role").header("Authorization", TestJwt.bearer(1L, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"));
    }

    @Test
    @DisplayName("[400] Invalid enum value in body")
    void patchRole_InvalidEnum() throws Exception {
        mockMvc.perform(patch("/users/2/role").header("Authorization", TestJwt.bearer(1L, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"SUPERUSER\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("[204] ADMIN deletes a user")
    void delete_AsAdmin() throws Exception {
        mockMvc.perform(delete("/users/2").header("Authorization", TestJwt.bearer(1L, "ADMIN")))
                .andExpect(status().isNoContent());
        verify(userService).deleteUser(2L, 1L);
    }

    @Test
    @DisplayName("[400] Non-numeric id")
    void badId() throws Exception {
        mockMvc.perform(get("/users/abc").header("Authorization", TestJwt.bearer(1L, "ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }
}
