package com.lms.user.service;

import com.lms.common.dto.user.BorrowEligibilityUserDTO;
import com.lms.user.dto.UpdateUserRequest;
import com.lms.user.entity.Users;

import java.util.Map;
import java.util.List;

/**
 * User service interface
 */
public interface UserService {

    /**
     * Get user by ID
     */
    Users getUserById(Long userId);

    /**
     * Get user by username
     */
    Users getUserByUsername(String username);

    /**
     * Get the minimum user profile required by the borrow domain.
     */
    BorrowEligibilityUserDTO getBorrowEligibilityUser(Long userId);

    /**
     * Update user profile
     */
    Users updateProfile(Long userId, UpdateUserRequest request);

    /**
     * Change current user password.
     */
    void changePassword(Long userId, String oldPassword, String newPassword);

    /**
     * Update user status (admin)
     */
    void updateStatus(Long userId, Integer status);

    /**
     * Get all users (admin)
     */
    List<Users> getAllUsers();

    /**
     * Get users by status
     */
    List<Users> getUsersByStatus(Integer status);

    /**
     * Get paginated users with legacy-compatible filters.
     */
    Map<String, Object> getUserPage(Integer pageNum, Integer pageSize, Integer status, String keyword);

    /**
     * Update user status by username for legacy-compatible admin API.
     */
    void updateStatusByUsername(String username, Integer status);

    /**
     * Delete user (admin)
     */
    void deleteUser(Long userId);

    /**
     * Soft delete by username for legacy-compatible admin API.
     */
    void deleteUserByUsername(String username);
}
