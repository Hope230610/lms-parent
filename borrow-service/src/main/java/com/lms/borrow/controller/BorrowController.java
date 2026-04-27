package com.lms.borrow.controller;

import com.lms.borrow.entity.BorrowRecord;
import com.lms.borrow.service.BorrowService;
import com.lms.common.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Borrow controller
 */
@Tag(name = "Borrow", description = "Borrow management APIs")
@RestController
@RequestMapping("/borrow")
@RequiredArgsConstructor
public class BorrowController {

    private final BorrowService borrowService;

    @Operation(summary = "Apply for borrow", description = "User applies to borrow a book")
    @PostMapping("/applyBorrow")
    public Result<?> applyBorrow(
            @RequestParam("bookId") Long bookId,
            @RequestParam(name = "days", defaultValue = "30") Integer days,
            @AuthenticationPrincipal Long userId) {
        borrowService.userApplyBorrow(userId, bookId, days);
        return Result.success("Borrow application submitted");
    }

    @Operation(summary = "Admin approve borrow", description = "Admin creates a direct borrow record")
    @PostMapping("/adminApprove")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<?> adminApprove(
            @RequestParam("userId") Long userId,
            @RequestParam("bookId") Long bookId,
            @RequestParam(name = "days", defaultValue = "30") Integer days) {
        borrowService.adminApproveBorrow(userId, bookId, days);
        return Result.success("Borrow approved");
    }

    @Operation(summary = "List pending borrow applications", description = "List borrow applications waiting for approval")
    @GetMapping("/adminPendingBorrow")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<BorrowRecord>> adminPendingBorrow() {
        return Result.success(borrowService.listPendingBorrowApplies());
    }

    @Operation(summary = "Approve borrow application", description = "Approve a pending borrow application")
    @PostMapping("/adminApproveApply/{recordId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<?> adminApproveApply(@PathVariable("recordId") Long recordId) {
        borrowService.adminApproveApply(recordId);
        return Result.success("Borrow application approved");
    }

    @Operation(summary = "Reject borrow application", description = "Reject a pending borrow application")
    @PostMapping("/adminRejectApply/{recordId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<?> adminRejectApply(@PathVariable("recordId") Long recordId) {
        borrowService.adminRejectApply(recordId);
        return Result.success("Borrow application rejected");
    }

    @Operation(summary = "Request return", description = "User requests to return a borrowed book")
    @PostMapping("/userRequestReturn/{recordId}")
    public Result<?> userRequestReturn(@PathVariable("recordId") Long recordId,
                                       @AuthenticationPrincipal Long userId) {
        borrowService.userRequestReturn(userId, recordId);
        return Result.success("Return request submitted");
    }

    @Operation(summary = "Confirm return", description = "Admin confirms return")
    @PostMapping("/adminConfirmReturn/{recordId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<?> adminConfirmReturn(@PathVariable("recordId") Long recordId) {
        borrowService.adminConfirmReturn(recordId);
        return Result.success("Return confirmed");
    }

    @Operation(summary = "Apply renew", description = "User applies to renew a borrow")
    @PostMapping("/userApplyRenew/{recordId}")
    public Result<?> userApplyRenew(@PathVariable("recordId") Long recordId,
                                    @RequestParam(name = "extendDays", defaultValue = "15") Integer extendDays,
                                    @AuthenticationPrincipal Long userId) {
        borrowService.userApplyRenew(userId, recordId, extendDays);
        return Result.success("Renew application submitted");
    }

    @Operation(summary = "List my borrow records", description = "Get current user's borrow records")
    @GetMapping("/myBorrowRecords")
    public Result<List<BorrowRecord>> myBorrowRecords(@AuthenticationPrincipal Long userId) {
        return Result.success(borrowService.listUserRecords(userId));
    }

    @Operation(summary = "List pending renew applications", description = "List renew applications waiting for approval")
    @GetMapping("/adminPendingRenew")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<BorrowRecord>> adminPendingRenew() {
        return Result.success(borrowService.listPendingRenewApplies());
    }

    @Operation(summary = "Approve renew", description = "Approve a pending renew application")
    @PostMapping("/adminApproveRenew/{recordId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<?> adminApproveRenew(@PathVariable("recordId") Long recordId) {
        borrowService.adminApproveRenew(recordId);
        return Result.success("Renew approved");
    }

    @Operation(summary = "Reject renew", description = "Reject a pending renew application")
    @PostMapping("/adminRejectRenew/{recordId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<?> adminRejectRenew(@PathVariable("recordId") Long recordId) {
        borrowService.adminRejectRenew(recordId);
        return Result.success("Renew rejected");
    }

    @Operation(summary = "Admin renew directly", description = "Admin directly extends a borrow")
    @PostMapping("/adminRenew/{recordId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<?> adminRenew(@PathVariable("recordId") Long recordId,
                                @RequestParam(name = "extendDays", defaultValue = "15") Integer extendDays) {
        borrowService.adminRenew(recordId, extendDays);
        return Result.success("Borrow renewed");
    }

    @Operation(summary = "List pending applications", description = "List pending borrow and renew applications")
    @GetMapping("/adminPending")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> adminPending(
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "page", defaultValue = "1") Integer page,
            @RequestParam(name = "size", defaultValue = "20") Integer size) {
        return Result.success(borrowService.listPendingApplies(type, page, size));
    }

    @Operation(summary = "Preview fine", description = "Preview fine calculation")
    @GetMapping("/adminComputeFine/{recordId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> adminComputeFinePreview(@PathVariable("recordId") Long recordId) {
        return Result.success(borrowService.computeFinePreview(recordId, BigDecimal.ONE));
    }

    @Operation(summary = "Compute fine", description = "Compute fine for one borrow record")
    @PostMapping("/adminComputeFine/{recordId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<?> adminComputeFine(@PathVariable("recordId") Long recordId,
                                      @RequestParam(name = "ratePerDay", defaultValue = "1.0") BigDecimal ratePerDay) {
        borrowService.adminComputeFine(recordId, ratePerDay);
        return Result.success("Fine computed");
    }

    @Operation(summary = "Compute overdue fines", description = "Compute overdue fines in batch")
    @PostMapping("/adminComputeOverdueFines")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<?> adminComputeOverdueFines(@RequestParam(name = "ratePerDay", defaultValue = "1.0") BigDecimal ratePerDay) {
        int count = borrowService.adminComputeOverdueFines(ratePerDay);
        return Result.success("Processed " + count + " overdue records");
    }

    @Operation(summary = "Confirm return with damage", description = "Confirm return and optionally mark damage")
    @PatchMapping("/adminConfirmReturn/{recordId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<?> adminConfirmReturnWithDamage(
            @PathVariable("recordId") Long recordId,
            @RequestBody(required = false) Map<String, Object> request) {
        Map<String, Object> payload = request == null ? new HashMap<>() : request;
        Boolean damage = Boolean.TRUE.equals(payload.get("damage"));
        String damageDescription = payload.get("damageDescription") == null
                ? null
                : String.valueOf(payload.get("damageDescription"));
        BigDecimal damageFine = payload.get("damageFine") == null
                ? null
                : new BigDecimal(String.valueOf(payload.get("damageFine")));
        borrowService.adminConfirmReturnWithDamage(recordId, damage, damageDescription, damageFine);
        return Result.success("Return confirmed");
    }

    @Operation(summary = "Check my fines", description = "List borrow records that already have fines")
    @GetMapping("/checkMyFines")
    public Result<List<BorrowRecord>> checkMyFines(@AuthenticationPrincipal Long userId) {
        return Result.success(borrowService.listUserFines(userId));
    }
}
