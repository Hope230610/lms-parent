package com.lms.book.controller;

import com.lms.book.service.BorrowInventoryService;
import com.lms.common.dto.inventory.InventoryCheckoutRequest;
import com.lms.common.dto.inventory.InventoryCopyChangeResponse;
import com.lms.common.dto.inventory.InventoryCopyRequest;
import com.lms.common.dto.inventory.InventoryReturnRequest;
import com.lms.common.dto.inventory.InventoryRollbackRequest;
import com.lms.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/inventory/borrow")
@RequiredArgsConstructor
@PreAuthorize("hasRole('INTERNAL')")
public class InternalBorrowInventoryController {

    private final BorrowInventoryService borrowInventoryService;

    @PostMapping("/reserve")
    public Result<InventoryCopyChangeResponse> reserve(
            @RequestBody InventoryCopyRequest request,
            @AuthenticationPrincipal Long operatorId) {
        return Result.success(borrowInventoryService.reserveAvailableCopy(request, operatorId));
    }

    @PostMapping("/checkout")
    public Result<InventoryCopyChangeResponse> checkout(
            @RequestBody InventoryCheckoutRequest request,
            @AuthenticationPrincipal Long operatorId) {
        return Result.success(borrowInventoryService.checkoutCopy(request, operatorId));
    }

    @PostMapping("/release")
    public Result<InventoryCopyChangeResponse> release(
            @RequestBody InventoryCopyRequest request,
            @AuthenticationPrincipal Long operatorId) {
        return Result.success(borrowInventoryService.releaseReservedCopy(request, operatorId));
    }

    @PostMapping("/return")
    public Result<InventoryCopyChangeResponse> confirmReturn(
            @RequestBody InventoryReturnRequest request,
            @AuthenticationPrincipal Long operatorId) {
        return Result.success(borrowInventoryService.confirmReturn(request, operatorId));
    }

    @PostMapping("/rollback-checkout")
    public Result<InventoryCopyChangeResponse> rollbackCheckout(
            @RequestBody InventoryRollbackRequest request,
            @AuthenticationPrincipal Long operatorId) {
        return Result.success(borrowInventoryService.rollbackCheckout(request, operatorId));
    }
}
