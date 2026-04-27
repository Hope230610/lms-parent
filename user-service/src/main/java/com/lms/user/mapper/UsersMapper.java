package com.lms.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lms.user.entity.Users;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * User mapper
 */
public interface UsersMapper extends BaseMapper<Users> {

    /**
     * Find user by username
     */
    Users findByUsername(@Param("username") String username);

    /**
     * Find user by email
     */
    Users findByEmail(@Param("email") String email);

    /**
     * Get all users (for admin)
     */
    List<Users> selectAllUsers();

    /**
     * Get users by status
     */
    List<Users> selectByStatus(@Param("status") Integer status);

    /**
     * Legacy-compatible paged query.
     */
    List<Users> selectUsers(@Param("status") Integer status, @Param("keyword") String keyword);
}
