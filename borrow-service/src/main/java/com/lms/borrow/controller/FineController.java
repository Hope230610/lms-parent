package com.lms.borrow.controller;

import com.lms.borrow.entity.Fine;
import com.lms.borrow.service.BorrowService;
import com.lms.common.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Fine controller
 */
@Tag(name = "Fines", description = "Fine management APIs")
@RestController
@RequestMapping("/fines")
@RequiredArgsConstructor
public class FineController {

    private final BorrowService borrowService;

    @Operation(summary = "Get my fines", description = "Get current user's fine records")
    @GetMapping("/getFineRecords")
    public Result<List<Fine>> getFineRecords(@AuthenticationPrincipal Long userId) {
        return Result.success(borrowService.getMyFineRecords(userId));
    }

    @Operation(summary = "Pay fine", description = "Pay a fine")
    @PostMapping("/payFine/{fineId}")
    public Result<?> payFine(@PathVariable("fineId") Long fineId,
                             @AuthenticationPrincipal Long userId) {
        borrowService.payFine(fineId, userId);
        return Result.success("Fine paid");
    }

    @Operation(summary = "Admin reduce fine", description = "Reduce a fine amount")
    @PostMapping("/adminReduceFine/{fineId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<?> adminReduceFine(@PathVariable("fineId") Long fineId,
                                     @RequestParam(name = "reduceAmount", defaultValue = "0.0") BigDecimal reduceAmount) {
        borrowService.adminReduceFine(fineId, reduceAmount);
        return Result.success("Fine reduced");
    }

    @Operation(summary = "Admin fine stats", description = "Get fine statistics")
    @GetMapping("/adminFineStats")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> adminFineStats() {
        return Result.success(borrowService.adminFineStats());
    }

    @Operation(summary = "Get my fines", description = "Get current user's fine records")
    @GetMapping("/myFines")
    public Result<List<Fine>> myFines(@AuthenticationPrincipal Long userId) {
        return Result.success(borrowService.getMyFineRecords(userId));
    }

    @Operation(summary = "Pay fine", description = "Pay a fine")
    @PostMapping("/pay/{fineId}")
    public Result<?> payFineAlias(@PathVariable("fineId") Long fineId,
                                  @AuthenticationPrincipal Long userId) {
        borrowService.payFine(fineId, userId);
        return Result.success("Fine paid");
    }

    @Operation(summary = "Get all fines", description = "Get all fines")
    @GetMapping("/all")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<Fine>> getAllFines() {
        return Result.success(borrowService.getAllFines());
    }
}
