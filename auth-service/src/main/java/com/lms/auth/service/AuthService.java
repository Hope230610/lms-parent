package com.lms.auth.service;

import com.lms.auth.dto.LoginRequest;
import com.lms.auth.dto.LoginResponse;
import com.lms.auth.dto.RegisterRequest;
import com.lms.auth.dto.ChangePasswordRequest;

/**
 * Auth service interface
 */
public interface AuthService {

    /**
     * User login
     */
    LoginResponse login(LoginRequest request);

    /**
     * User registration
     */
    void register(RegisterRequest request);

    /**
     * Logout
     */
    void logout(String token);

    /**
     * Validate token
     */
    boolean validateToken(String token);

    /**
     * Get current user info
     */
    Object getCurrentUser(Long userId);

    /**
     * Legacy-compatible logged-in password change.
     */
    void changePassword(Long userId, ChangePasswordRequest request);
}
