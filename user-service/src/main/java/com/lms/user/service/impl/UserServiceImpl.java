package com.lms.user.service.impl;

import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.common.constant.Constants;
import com.lms.common.dto.user.BorrowEligibilityUserDTO;
import com.lms.user.dto.UpdateUserRequest;
import com.lms.user.entity.Users;
import com.lms.user.mapper.UsersMapper;
import com.lms.user.service.UserService;
import com.lms.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * User service implementation
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final String USER_CACHE_PREFIX = "user:info:";

    private final UsersMapper usersMapper;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public Users getUserById(Long userId) {
        String cacheKey = userCacheKey(userId);
        String cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached != null && !cached.isBlank()) {
            try {
                return objectMapper.readValue(cached, Users.class);
            } catch (Exception e) {
                log.warn("Failed to parse user cache for {}", userId, e);
            }
        }
        Users user = usersMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "User not found");
        }
        user.setPassword(null);
        try {
            redisTemplate.opsForValue().set(cacheKey, objectMapper.writeValueAsString(user), Duration.ofMinutes(30));
        } catch (Exception e) {
            log.warn("Failed to write user cache for {}", userId, e);
        }
        return user;
    }

    @Override
    public Users getUserByUsername(String username) {
        Users user = usersMapper.findByUsername(username);
        if (user == null) {
            throw new BusinessException(404, "User not found");
        }
        user.setPassword(null);
        return user;
    }

    @Override
    public BorrowEligibilityUserDTO getBorrowEligibilityUser(Long userId) {
        Users user = getUserById(userId);
        return BorrowEligibilityUserDTO.builder()
                .userId(user.getUserId())
                .role(user.getRole())
                .status(user.getStatus())
                .emailVerified(user.getEmailVerified())
                .build();
    }

    @Override
    @Transactional
    public Users updateProfile(Long userId, UpdateUserRequest request) {
        if (userId == null) {
            throw new BusinessException(401, "Login required");
        }
        Users user = usersMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "User not found");
        }

        // Check if email is changed and already exists
        if (request.getEmail() != null && !request.getEmail().equals(user.getEmail())) {
            Users existingUser = usersMapper.findByEmail(request.getEmail());
            if (existingUser != null && !existingUser.getUserId().equals(userId)) {
                throw new BusinessException(400, "Email already exists");
            }
            user.setEmailVerified(0); // Reset email verification
        }

        // Update fields
        if (request.getName() != null) {
            user.setName(request.getName());
        }
        if (request.getPhone() != null) {
            user.setPhone(request.getPhone());
        }
        if (request.getEmail() != null) {
            user.setEmail(request.getEmail());
        }

        user.setUpdateTime(LocalDateTime.now());
        usersMapper.updateById(user);
        redisTemplate.delete(userCacheKey(userId));

        log.info("User profile updated: {}", userId);
        user.setPassword(null);
        return user;
    }

    @Override
    @Transactional
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        if (userId == null) {
            throw new BusinessException(401, "Login required");
        }
        Users user = usersMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "User not found");
        }
        if (oldPassword == null || oldPassword.isBlank()) {
            throw new BusinessException(400, "Old password is required");
        }
        if (newPassword == null || newPassword.isBlank()) {
            throw new BusinessException(400, "New password is required");
        }
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new BusinessException(400, "Old password is incorrect");
        }

        validatePasswordFormat(newPassword);
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setUpdateTime(LocalDateTime.now());
        usersMapper.updateById(user);
        redisTemplate.delete(userCacheKey(userId));
        redisTemplate.delete(legacyLoginTokenKey(userId));

        log.info("User password updated: {}", userId);
    }

    @Override
    @Transactional
    public void updateStatus(Long userId, Integer status) {
        Users user = usersMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "User not found");
        }

        user.setStatus(status);
        user.setUpdateTime(LocalDateTime.now());
        usersMapper.updateById(user);
        redisTemplate.delete(userCacheKey(userId));

        log.info("User status updated: {}, status: {}", userId, status);
    }

    @Override
    public List<Users> getAllUsers() {
        List<Users> users = usersMapper.selectAllUsers();
        users.forEach(u -> u.setPassword(null));
        return users;
    }

    @Override
    public List<Users> getUsersByStatus(Integer status) {
        List<Users> users = usersMapper.selectByStatus(status);
        users.forEach(u -> u.setPassword(null));
        return users;
    }

    @Override
    public Map<String, Object> getUserPage(Integer pageNum, Integer pageSize, Integer status, String keyword) {
        int resolvedPageNum = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int resolvedPageSize = pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 100);

        PageHelper.startPage(resolvedPageNum, resolvedPageSize);
        List<Users> users = usersMapper.selectUsers(status, keyword);
        users.forEach(user -> user.setPassword(null));

        PageInfo<Users> pageInfo = new PageInfo<>(users);
        Map<String, Object> result = new HashMap<>();
        result.put("list", pageInfo.getList());
        result.put("total", pageInfo.getTotal());
        return result;
    }

    @Override
    @Transactional
    public void updateStatusByUsername(String username, Integer status) {
        if (username == null || username.isBlank()) {
            throw new BusinessException(400, "Username is required");
        }
        Users user = usersMapper.findByUsername(username.trim());
        if (user == null) {
            throw new BusinessException(404, "User not found");
        }
        updateStatus(user.getUserId(), status);
    }

    @Override
    @Transactional
    public void deleteUser(Long userId) {
        Users user = usersMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "User not found");
        }

        // Soft delete - keep data, align semantics with LibraryMS: 2 = deleted.
        user.setStatus(Constants.UserStatus.DELETED);
        user.setUpdateTime(LocalDateTime.now());
        usersMapper.updateById(user);
        redisTemplate.delete(userCacheKey(userId));

        log.info("User deleted: {}", userId);
    }

    @Override
    @Transactional
    public void deleteUserByUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new BusinessException(400, "Username is required");
        }
        Users user = usersMapper.findByUsername(username.trim());
        if (user == null) {
            throw new BusinessException(404, "User not found");
        }
        deleteUser(user.getUserId());
    }

    private void validatePasswordFormat(String password) {
        if (password.length() < 8 || password.length() > 20) {
            throw new BusinessException(400, "Password length must be between 8 and 20");
        }
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;
        for (char c : password.toCharArray()) {
            if (Character.isUpperCase(c)) {
                hasUpper = true;
            } else if (Character.isLowerCase(c)) {
                hasLower = true;
            } else if (Character.isDigit(c)) {
                hasDigit = true;
            } else {
                hasSpecial = true;
            }
        }
        if (!hasUpper || !hasLower || !hasDigit || !hasSpecial) {
            throw new BusinessException(400, "Password must include upper, lower, digit and special characters");
        }
    }

    private String userCacheKey(Long userId) {
        return USER_CACHE_PREFIX + userId;
    }

    private String legacyLoginTokenKey(Long userId) {
        return "login:token:" + userId;
    }
}
