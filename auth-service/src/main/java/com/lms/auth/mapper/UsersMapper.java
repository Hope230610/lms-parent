package com.lms.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lms.auth.entity.Users;
import org.apache.ibatis.annotations.Param;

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
}
