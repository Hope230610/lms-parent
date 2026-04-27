package com.lms.user.controller;

import com.lms.common.dto.user.BorrowEligibilityUserDTO;
import com.lms.common.exception.GlobalExceptionHandler;
import com.lms.user.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.TestSecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InternalUserController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, InternalUserControllerTest.MethodSecurityConfig.class})
class InternalUserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @AfterEach
    void clearSecurityContext() {
        TestSecurityContextHolder.clearContext();
    }

    @Test
    void getBorrowEligibilityProfile_returnsMinimalBorrowUserData() throws Exception {
        given(userService.getBorrowEligibilityUser(7L)).willReturn(BorrowEligibilityUserDTO.builder()
                .userId(7L)
                .role("USER")
                .status(1)
                .emailVerified(1)
                .build());

        TestSecurityContextHolder.setAuthentication(new UsernamePasswordAuthenticationToken(
                0L,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_INTERNAL"))
        ));

        mockMvc.perform(get("/internal/users/7/borrow-profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(7))
                .andExpect(jsonPath("$.data.role").value("USER"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.emailVerified").value(1));
    }

    @Test
    void getBorrowEligibilityProfile_deniesNonInternalRole() throws Exception {
        TestSecurityContextHolder.setAuthentication(new UsernamePasswordAuthenticationToken(
                1L,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));

        mockMvc.perform(get("/internal/users/7/borrow-profile"))
                .andExpect(status().isForbidden());
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityConfig {
    }

    @SpringBootApplication(scanBasePackages = "com.lms.user.controller")
    static class TestApplication {
    }
}
