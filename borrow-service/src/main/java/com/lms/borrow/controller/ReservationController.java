package com.lms.borrow.controller;

import com.lms.borrow.entity.BookReservation;
import com.lms.borrow.service.BorrowService;
import com.lms.common.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Reservation controller
 */
@Tag(name = "Reservations", description = "Book reservation APIs")
@RestController
@RequestMapping("/reserve")
@RequiredArgsConstructor
public class ReservationController {

    private final BorrowService borrowService;

    @Operation(summary = "Reserve book", description = "Reserve a book")
    @PostMapping
    public Result<BookReservation> reserveBook(
            @RequestParam("bookId") Long bookId,
            @AuthenticationPrincipal Long userId) {
        BookReservation reservation = borrowService.reserveBook(userId, bookId);
        return Result.success(reservation);
    }

    @Operation(summary = "Cancel reservation", description = "Cancel a reservation")
    @DeleteMapping("/{reservationId}")
    public Result<Void> cancelReservation(
            @PathVariable("reservationId") Long reservationId,
            @AuthenticationPrincipal Long userId) {
        borrowService.cancelReservation(reservationId, userId);
        return Result.success();
    }

    @Operation(summary = "Get my reservations", description = "Get current user's reservations")
    @GetMapping("/myReservations")
    public Result<List<BookReservation>> myReservations(@AuthenticationPrincipal Long userId) {
        List<BookReservation> reservations = borrowService.getMyReservations(userId);
        return Result.success(reservations);
    }
}
