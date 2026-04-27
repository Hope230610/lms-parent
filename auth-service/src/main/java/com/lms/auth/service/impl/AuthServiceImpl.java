package com.lms.auth.service.impl;

import com.lms.auth.dto.ChangePasswordRequest;
import com.lms.auth.dto.LoginRequest;
import com.lms.auth.dto.LoginResponse;
import com.lms.auth.dto.RegisterRequest;
import com.lms.common.constant.Constants;
import com.lms.auth.entity.Users;
import com.lms.auth.mapper.UsersMapper;
import com.lms.auth.service.AuthService;
import com.lms.common.exception.BusinessException;
import com.lms.common.service.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
 * Auth service implementation
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UsersMapper usersMapper;
    private final StringRedisTemplate redisTemplate;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    @Value("${jwt.expiration:7200000}")
    private long jwtExpiration;

    /**
     * Login lockout configuration
     */
    private static final int MAX_LOGIN_ATTEMPTS = 5;
    private static final long LOCKOUT_DURATION = 30; // minutes

    @Override
    public LoginResponse login(LoginRequest request) {
        String username = request.getUsername();
        String password = request.getPassword();

        // Check login lockout
        checkLoginLockout(username);

        // Find user by username or email
        Users user = usersMapper.findByUsername(username);
        if (user == null) {
            user = usersMapper.findByEmail(username);
        }

        if (user == null) {
            recordFailedLoginAttempt(username);
            throw new BusinessException(401, "Invalid username or password");
        }

        // Check user status
        if (user.getStatus() == null || !Constants.UserStatus.NORMAL.equals(user.getStatus())) {
            throw new BusinessException(403, "Account is disabled");
        }

        // Verify password
        if (!passwordEncoder.matches(password, user.getPassword())) {
            recordFailedLoginAttempt(username);
            throw new BusinessException(401, "Invalid username or password");
        }

        // Clear failed login attempts
        clearFailedLoginAttempts(username);

        // Generate JWT token
        String token = jwtService.generateToken(user.getUserId(), user.getUsername(), user.getRole(), jwtExpiration);
        String jti = jwtService.getJti(token);
        if (jti == null || jti.isBlank()) {
            throw new BusinessException(500, "Failed to generate token");
        }

        // Store session in Redis
        redisTemplate.opsForValue().set(
                sessionKey(jti),
                user.getUserId().toString(),
                jwtExpiration,
                TimeUnit.MILLISECONDS
        );
        redisTemplate.opsForValue().set(
                currentSessionKey(user.getUserId()),
                jti,
                jwtExpiration,
                TimeUnit.MILLISECONDS
        );

        log.info("User logged in: {}", user.getUsername());

        return LoginResponse.builder()
                .token(token)
                .userId(user.getUserId())
                .username(user.getUsername())
                .role(user.getRole())
                .name(user.getName())
                .email(user.getEmail())
                .build();
    }

    @Override
    public void register(RegisterRequest request) {
        // Check if username already exists
        Users existingUser = usersMapper.findByUsername(request.getUsername());
        if (existingUser != null) {
            throw new BusinessException(400, "Username already exists");
        }

        // Check if email already exists
        Users existingEmail = usersMapper.findByEmail(request.getEmail());
        if (existingEmail != null) {
            throw new BusinessException(400, "Email already exists");
        }

        // Create new user
        Users user = new Users();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setEmail(request.getEmail());
        user.setName(request.getName());
        user.setPhone(request.getPhone());
        user.setRole("USER");
        user.setStatus(Constants.UserStatus.NORMAL);
        user.setEmailVerified(0);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());

        usersMapper.insert(user);

        log.info("New user registered: {}", user.getUsername());
    }

    @Override
    public void logout(String token) {
        if (token != null && !token.isEmpty()) {
            String jti = jwtService.getJti(token);
            if (jti != null && !jti.isBlank()) {
                redisTemplate.delete(sessionKey(jti));
                Long userId = jwtService.getUserId(token);
                if (userId != null) {
                    redisTemplate.delete(currentSessionKey(userId));
                }
            }
            log.info("User logged out, session revoked");
        }
    }

    @Override
    public boolean validateToken(String token) {
        if (!jwtService.validateToken(token)) {
            return false;
        }
        String jti = jwtService.getJti(token);
        if (jti == null || jti.isBlank()) {
            return false;
        }
        Boolean hasSession = redisTemplate.hasKey(sessionKey(jti));
        return Boolean.TRUE.equals(hasSession);
    }

    @Override
    public Object getCurrentUser(Long userId) {
        Users user = usersMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "User not found");
        }
        // Return user info without password
        user.setPassword(null);
        return user;
    }

    @Override
    public void changePassword(Long userId, ChangePasswordRequest request) {
        if (userId == null) {
            throw new BusinessException(401, "Login required");
        }
        if (request == null || request.getOldPassword() == null || request.getOldPassword().isBlank()) {
            throw new BusinessException(400, "Old password is required");
        }
        if (request.getNewPassword() == null || request.getNewPassword().isBlank()) {
            throw new BusinessException(400, "New password is required");
        }

        Users user = usersMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "User not found");
        }
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw new BusinessException(400, "Old password is incorrect");
        }

        validatePasswordFormat(request.getNewPassword());
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setUpdateTime(LocalDateTime.now());
        usersMapper.updateById(user);

        redisTemplate.delete("login:token:" + userId);
        String currentJti = findCurrentSessionJti(userId);
        if (currentJti != null) {
            redisTemplate.delete(sessionKey(currentJti));
        }
        redisTemplate.delete(currentSessionKey(userId));
    }

    /**
     * Check if user is locked out
     */
    private void checkLoginLockout(String username) {
        String lockoutKey = "login:lockout:" + username;
        String lockoutValue = redisTemplate.opsForValue().get(lockoutKey);
        if (lockoutValue != null) {
            throw new BusinessException(403, "Account is locked. Please try again later.");
        }
    }

    /**
     * Record failed login attempt
     */
    private void recordFailedLoginAttempt(String username) {
        String attemptsKey = "login:attempts:" + username;
        Long attempts = redisTemplate.opsForValue().increment(attemptsKey);

        if (attempts != null && attempts == 1) {
            // Set expiration for first attempt counter
            redisTemplate.expire(attemptsKey, 30, TimeUnit.MINUTES);
        }

        if (attempts != null && attempts >= MAX_LOGIN_ATTEMPTS) {
            // Lock out user
            String lockoutKey = "login:lockout:" + username;
            redisTemplate.opsForValue().set(lockoutKey, "locked", LOCKOUT_DURATION, TimeUnit.MINUTES);
            // Delete attempts counter
            redisTemplate.delete(attemptsKey);
            log.warn("User locked out due to multiple failed login attempts: {}", username);
            throw new BusinessException(403, "Too many failed attempts. Account locked for 30 minutes.");
        }
    }

    /**
     * Clear failed login attempts
     */
    private void clearFailedLoginAttempts(String username) {
        redisTemplate.delete("login:attempts:" + username);
    }

    private String sessionKey(String jti) {
        return "jwt:session:" + jti;
    }

    private String findCurrentSessionJti(Long userId) {
        return redisTemplate.opsForValue().get(currentSessionKey(userId));
    }

    private String currentSessionKey(Long userId) {
        return "jwt:session:user:" + userId;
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
}
