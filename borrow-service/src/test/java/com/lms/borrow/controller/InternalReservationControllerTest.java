package com.lms.borrow.controller;

import com.lms.borrow.service.BorrowService;
import com.lms.common.dto.reservation.ReservationQueueSummaryDTO;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InternalReservationController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, InternalReservationControllerTest.MethodSecurityConfig.class})
class InternalReservationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BorrowService borrowService;

    @AfterEach
    void clearSecurityContext() {
        TestSecurityContextHolder.clearContext();
    }

    @Test
    void getQueueSummaries_returnsActiveReservationCountsForInternalRole() throws Exception {
        given(borrowService.getActiveReservationSummaries(List.of(11L, 12L))).willReturn(List.of(
                ReservationQueueSummaryDTO.builder()
                        .bookId(11L)
                        .activeReservationCount(2)
                        .build()
        ));

        TestSecurityContextHolder.setAuthentication(new UsernamePasswordAuthenticationToken(
                0L,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_INTERNAL"))
        ));

        mockMvc.perform(get("/internal/reservations/books/queue-summary")
                        .param("bookIds", "11", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].bookId").value(11))
                .andExpect(jsonPath("$.data[0].activeReservationCount").value(2));
    }

    @Test
    void getQueueSummaries_deniesNonInternalRole() throws Exception {
        TestSecurityContextHolder.setAuthentication(new UsernamePasswordAuthenticationToken(
                1L,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));

        mockMvc.perform(get("/internal/reservations/books/queue-summary")
                        .param("bookIds", "11"))
                .andExpect(status().isForbidden());
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityConfig {
    }

    @SpringBootApplication(scanBasePackages = "com.lms.borrow.controller")
    static class TestApplication {
    }
}
