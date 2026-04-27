package com.lms.user.controller;

import com.lms.common.result.Result;
import com.lms.user.entity.Users;
import com.lms.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import java.util.List;

/**
 * Admin controller for user management
 */
@Tag(name = "Admin User Management", description = "Admin user management APIs")
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Slf4j
public class AdminController {

    private final UserService userService;

    @Operation(summary = "Get all users", description = "Get all users (admin only)")
    @GetMapping("/users")
    public Result<List<Users>> getAllUsers() {
        return Result.success(userService.getAllUsers());
    }

    @Operation(summary = "Get users by status", description = "Get users by status (admin only)")
    @GetMapping("/users/status/{status}")
    public Result<List<Users>> getUsersByStatus(@PathVariable Integer status) {
        return Result.success(userService.getUsersByStatus(status));
    }

    @Operation(summary = "Update user status", description = "Enable or disable user (admin only)")
    @PutMapping("/users/{userId}/status")
    public Result<Void> updateUserStatus(
            @PathVariable Long userId,
            @RequestParam Integer status,
            @AuthenticationPrincipal Long adminId) {
        userService.updateStatus(userId, status);
        log.info("Admin updated user status: admin {}, user {}, status {}", adminId, userId, status);
        return Result.success();
    }

    @Operation(summary = "Delete user", description = "Soft delete user (admin only)")
    @DeleteMapping("/users/{userId}")
    public Result<Void> deleteUser(@PathVariable Long userId,
            @AuthenticationPrincipal Long adminId) {
        userService.deleteUser(userId);
        log.info("Admin deleted user: admin {}, user {}", adminId, userId);
        return Result.success();
    }

    @Operation(summary = "Get user list", description = "Get user list with pagination (admin only)")
    @GetMapping("/user-list")
    public Result<List<Users>> getUserList(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        // TODO: Implement pagination
        return Result.success(userService.getAllUsers());
    }
}
