package com.civicvote.auth.controller;

import com.civicvote.auth.dto.ApiResponse;
import com.civicvote.auth.dto.ChangePasswordRequest;
import com.civicvote.auth.dto.CreateUserRequest;
import com.civicvote.auth.dto.PageResponse;
import com.civicvote.auth.dto.UpdateRoleRequest;
import com.civicvote.auth.dto.UpdateStatusRequest;
import com.civicvote.auth.dto.UserResponse;
import com.civicvote.auth.entity.Role;
import com.civicvote.auth.security.AuthenticatedUser;
import com.civicvote.auth.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * User management.
 *  GET    /users                 200  ADMIN   (paged; ?role=VOTER&search=abc&page=0&size=20&sort=id,desc)
 *  GET    /users/{id}            200  ADMIN or the user themself
 *  POST   /users                 201  ADMIN   (only way to create another ADMIN)
 *  PATCH  /users/{id}/role       200  ADMIN
 *  PATCH  /users/{id}/status     200  ADMIN   (enable / disable account)
 *  DELETE /users/{id}            204  ADMIN
 *  PUT    /users/me/password     200  any authenticated user
 */
@RestController
@RequestMapping("/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PageResponse<UserResponse>>> listUsers(
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.ok("Users retrieved", userService.listUsers(role, search, pageable)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or #id == principal.userId")
    public ResponseEntity<ApiResponse<UserResponse>> getUser(@PathVariable @Positive Long id) {
        return ResponseEntity.ok(ApiResponse.ok("User retrieved", userService.getUser(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserResponse>> createUser(@Valid @RequestBody CreateUserRequest request) {
        UserResponse created = userService.createUser(request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}").buildAndExpand(created.getUserId()).toUri())
                .body(ApiResponse.created("User created", created));
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserResponse>> updateRole(@PathVariable @Positive Long id,
                                                                @Valid @RequestBody UpdateRoleRequest request,
                                                                @AuthenticationPrincipal AuthenticatedUser admin) {
        return ResponseEntity.ok(ApiResponse.ok("Role updated",
                userService.updateRole(id, request.getRole(), admin.getUserId())));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserResponse>> updateStatus(@PathVariable @Positive Long id,
                                                                  @Valid @RequestBody UpdateStatusRequest request,
                                                                  @AuthenticationPrincipal AuthenticatedUser admin) {
        return ResponseEntity.ok(ApiResponse.ok(request.getEnabled() ? "Account enabled" : "Account disabled",
                userService.updateStatus(id, request.getEnabled(), admin.getUserId())));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteUser(@PathVariable @Positive Long id,
                                           @AuthenticationPrincipal AuthenticatedUser admin) {
        userService.deleteUser(id, admin.getUserId());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/me/password")
    public ResponseEntity<ApiResponse<Void>> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                                            @AuthenticationPrincipal AuthenticatedUser user) {
        userService.changePassword(user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Password changed successfully", null));
    }
}
