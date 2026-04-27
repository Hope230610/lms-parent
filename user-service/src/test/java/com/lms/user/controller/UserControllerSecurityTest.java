package com.lms.user.controller;

import com.lms.common.exception.GlobalExceptionHandler;
import com.lms.common.service.JwtService;
import com.lms.user.entity.Users;
import com.lms.user.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.TestSecurityContextHolder;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, UserControllerSecurityTest.MethodSecurityConfig.class})
@TestPropertySource(properties = "jwt.secret=test-secret")
class UserControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private StringRedisTemplate redisTemplate;

    @AfterEach
    void clearSecurityContext() {
        TestSecurityContextHolder.clearContext();
    }

    @Test
    void getUserById_allowsSelf() throws Exception {
        Users user = new Users();
        user.setUserId(1L);
        given(userService.getUserById(1L)).willReturn(user);

        var auth = new UsernamePasswordAuthenticationToken(1L, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        TestSecurityContextHolder.setAuthentication(auth);
        mockMvc.perform(get("/user/1"))
                .andExpect(status().isOk());
    }

    @Test
    void getUserById_deniesOtherUser() throws Exception {
        given(userService.getUserById(anyLong())).willReturn(new Users());

        var auth = new UsernamePasswordAuthenticationToken(1L, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        TestSecurityContextHolder.setAuthentication(auth);
        mockMvc.perform(get("/user/2"))
                .andExpect(status().isForbidden());
    }

    @Test
    void getUserById_allowsAdmin() throws Exception {
        given(userService.getUserById(2L)).willReturn(new Users());

        var auth = new UsernamePasswordAuthenticationToken(99L, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        TestSecurityContextHolder.setAuthentication(auth);
        mockMvc.perform(get("/user/2"))
                .andExpect(status().isOk());
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityConfig {
    }

    @SpringBootApplication(scanBasePackages = "com.lms.user.controller")
    static class TestApplication {
    }
}
