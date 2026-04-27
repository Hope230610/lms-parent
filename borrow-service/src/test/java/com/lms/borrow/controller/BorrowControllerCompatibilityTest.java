package com.lms.borrow.controller;

import com.lms.borrow.service.BorrowService;
import com.lms.common.exception.GlobalExceptionHandler;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({BorrowController.class, FineController.class})
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, BorrowControllerCompatibilityTest.MethodSecurityConfig.class})
@TestPropertySource(properties = "jwt.secret=test-secret")
class BorrowControllerCompatibilityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BorrowService borrowService;

    @AfterEach
    void clearSecurityContext() {
        TestSecurityContextHolder.clearContext();
    }

    @Test
    void applyBorrow_acceptsLegacyQueryContract() throws Exception {
        var auth = new UsernamePasswordAuthenticationToken(1L, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        TestSecurityContextHolder.setAuthentication(auth);

        mockMvc.perform(post("/borrow/applyBorrow")
                        .param("bookId", "1")
                        .param("days", "30"))
                .andExpect(status().isOk());
    }

    @Test
    void adminPendingBorrow_deniesUserRole() throws Exception {
        var auth = new UsernamePasswordAuthenticationToken(1L, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        TestSecurityContextHolder.setAuthentication(auth);

        mockMvc.perform(get("/borrow/adminPendingBorrow"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminPendingBorrow_allowsAdminRole() throws Exception {
        given(borrowService.listPendingBorrowApplies()).willReturn(List.of());

        var auth = new UsernamePasswordAuthenticationToken(99L, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        TestSecurityContextHolder.setAuthentication(auth);

        mockMvc.perform(get("/borrow/adminPendingBorrow"))
                .andExpect(status().isOk());
    }

    @Test
    void adminFineStats_deniesUserRole() throws Exception {
        var auth = new UsernamePasswordAuthenticationToken(1L, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        TestSecurityContextHolder.setAuthentication(auth);

        mockMvc.perform(get("/fines/adminFineStats"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminFineStats_allowsAdminRole() throws Exception {
        given(borrowService.adminFineStats()).willReturn(Map.of());

        var auth = new UsernamePasswordAuthenticationToken(99L, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        TestSecurityContextHolder.setAuthentication(auth);

        mockMvc.perform(get("/fines/adminFineStats"))
                .andExpect(status().isOk());
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityConfig {
    }

    @SpringBootApplication(scanBasePackages = "com.lms.borrow.controller")
    static class TestApplication {
    }
}
