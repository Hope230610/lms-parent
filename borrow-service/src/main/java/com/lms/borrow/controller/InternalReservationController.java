package com.lms.borrow.controller;

import com.lms.borrow.service.BorrowService;
import com.lms.common.dto.reservation.ReservationQueueSummaryDTO;
import com.lms.common.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Internal Reservation APIs", description = "Internal APIs for cross-service reservation reads")
@RestController
@RequestMapping("/internal/reservations/books")
@RequiredArgsConstructor
@PreAuthorize("hasRole('INTERNAL')")
public class InternalReservationController {

    private final BorrowService borrowService;

    @Operation(summary = "Get reservation queue summaries", description = "Return active reservation counts for book-side display")
    @GetMapping("/queue-summary")
    public Result<List<ReservationQueueSummaryDTO>> getQueueSummaries(@RequestParam("bookIds") List<Long> bookIds) {
        return Result.success(borrowService.getActiveReservationSummaries(bookIds));
    }
}
