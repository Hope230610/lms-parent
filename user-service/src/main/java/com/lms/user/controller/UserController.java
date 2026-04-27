package com.lms.user.controller;

import com.lms.common.result.Result;
import com.lms.user.dto.UpdateUserRequest;
import com.lms.user.entity.Users;
import com.lms.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * User controller for profile management
 */
@Tag(name = "User Profile", description = "User profile management APIs")
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Operation(summary = "Get current user profile", description = "Get current logged in user profile")
    @GetMapping("/profile")
    public Result<Users> getProfile(@AuthenticationPrincipal Long userId) {
        Users user = userService.getUserById(userId);
        return Result.success(user);
    }

    @Operation(summary = "Update current user profile", description = "Update current logged in user profile")
    @PutMapping("/profile")
    public Result<Users> updateProfile(
            @AuthenticationPrincipal Long userId,
            @Valid @RequestBody UpdateUserRequest request) {
        Users user = userService.updateProfile(userId, request);
        return Result.success(user);
    }

    @Operation(summary = "Get user by ID", description = "Get user by ID")
    @GetMapping("/{userId}")
    public Result<Users> getUserById(@PathVariable("userId") Long userId) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        Long currentUserId = authentication != null && authentication.getPrincipal() instanceof Long p ? p : null;
        if (currentUserId == null) {
            throw new AccessDeniedException("Access denied");
        }
        boolean isAdmin = authentication != null
                && authentication.getAuthorities() != null
                && authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (!userId.equals(currentUserId) && !isAdmin) {
            throw new AccessDeniedException("Access denied");
        }
        Users user = userService.getUserById(userId);
        return Result.success(user);
    }
}
