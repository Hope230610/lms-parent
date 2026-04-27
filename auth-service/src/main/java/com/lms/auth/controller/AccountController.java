package com.lms.auth.controller;

import com.lms.auth.dto.ChangePasswordRequest;
import com.lms.auth.dto.LoginRequest;
import com.lms.auth.dto.LoginResponse;
import com.lms.auth.dto.RegisterRequest;
import com.lms.auth.service.AuthService;
import com.lms.common.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Account controller for authentication
 */
@Tag(name = "Authentication", description = "User authentication APIs")
@RestController
@RequestMapping("/account")
@RequiredArgsConstructor
public class AccountController {

    private final AuthService authService;

    @Operation(summary = "User login", description = "Login with username and password")
    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.login(request);
        return Result.success(response);
    }

    @Operation(summary = "User registration", description = "Register a new user account")
    @PostMapping("/register")
    public Result<Void> register(@Valid @RequestBody RegisterRequest request) {
        authService.register(request);
        return Result.success();
    }

    @Operation(summary = "User logout", description = "Logout and invalidate token")
    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        String token = extractToken(request);
        authService.logout(token);
        return Result.success();
    }

    @Operation(summary = "Get current user", description = "Get current logged in user info")
    @GetMapping("/current")
    public Result<Object> getCurrentUser(@AuthenticationPrincipal Long userId) {
        Object user = authService.getCurrentUser(userId);
        return Result.success(user);
    }

    @Operation(summary = "Email verification", description = "Verify user email")
    @GetMapping("/verify-email")
    public Result<Void> verifyEmail(@RequestParam String token) {
        // TODO: Implement email verification
        return Result.success();
    }

    @Operation(summary = "Forgot password", description = "Request password reset")
    @PostMapping("/forgot-password")
    public Result<Void> forgotPassword(@RequestParam String email) {
        // TODO: Implement forgot password
        return Result.success();
    }

    @Operation(summary = "Reset password", description = "Reset password with token")
    @PostMapping("/reset-password")
    public Result<Void> resetPassword(
            @AuthenticationPrincipal Long userId,
            @RequestBody(required = false) ChangePasswordRequest request,
            @RequestParam(required = false) String token,
            @RequestParam(required = false) String newPassword) {
        if (request != null && request.getOldPassword() != null && request.getNewPassword() != null) {
            authService.changePassword(userId, request);
            return Result.success();
        }
        // Keep placeholder behavior for the recovery flow until it is migrated in a later round.
        return Result.success();
    }

    /**
     * Extract token from request
     */
    private String extractToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
