package com.lms.borrow.feign;

import com.lms.common.dto.inventory.InventoryCheckoutRequest;
import com.lms.common.dto.inventory.InventoryCopyChangeResponse;
import com.lms.common.dto.inventory.InventoryCopyRequest;
import com.lms.common.dto.inventory.InventoryReturnRequest;
import com.lms.common.dto.inventory.InventoryRollbackRequest;
import com.lms.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

/**
 * Book service Feign client
 */
@FeignClient(name = "book-service", url = "${BOOK_SERVICE_URL:http://localhost:8083}")
public interface BookFeignClient {

    @GetMapping("/books/detailBook/{bookId}")
    Result<Object> getBookById(@PathVariable("bookId") Long bookId,
                                @RequestHeader("X-User-Id") String userIdHeader);

    @PostMapping("/internal/inventory/borrow/reserve")
    Result<InventoryCopyChangeResponse> reservePendingBorrow(@RequestBody InventoryCopyRequest request);

    @PostMapping("/internal/inventory/borrow/checkout")
    Result<InventoryCopyChangeResponse> checkoutCopy(@RequestBody InventoryCheckoutRequest request);

    @PostMapping("/internal/inventory/borrow/release")
    Result<InventoryCopyChangeResponse> releaseReservedCopy(@RequestBody InventoryCopyRequest request);

    @PostMapping("/internal/inventory/borrow/return")
    Result<InventoryCopyChangeResponse> confirmReturn(@RequestBody InventoryReturnRequest request);

    @PostMapping("/internal/inventory/borrow/rollback-checkout")
    Result<InventoryCopyChangeResponse> rollbackCheckout(@RequestBody InventoryRollbackRequest request);
}
