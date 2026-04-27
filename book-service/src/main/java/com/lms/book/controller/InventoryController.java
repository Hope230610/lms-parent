package com.lms.book.controller;

import com.lms.book.entity.Book;
import com.lms.book.entity.InventoryLog;
import com.lms.book.service.InventoryService;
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

import java.util.List;

@RestController
@RequestMapping("/inventory")
@RequiredArgsConstructor
@Tag(name = "Inventory", description = "库存管理接口")
public class InventoryController {

    private final InventoryService inventoryService;

    @PostMapping("/bookInbound")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "图书入库")
    public Result<Void> inbound(
            @AuthenticationPrincipal Long adminId,
            @RequestParam Long bookId,
            @RequestParam Integer quantity,
            @RequestParam(required = false) String reason) {
        inventoryService.inbound(adminId, bookId, quantity, reason);
        return Result.success();
    }

    @PostMapping("/bookScrap")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "图书报废")
    public Result<Void> scrap(
            @AuthenticationPrincipal Long adminId,
            @RequestParam Long bookId,
            @RequestParam Integer quantity,
            @RequestParam(required = false) String reason) {
        inventoryService.scrap(adminId, bookId, quantity, reason);
        return Result.success();
    }

    @GetMapping("/lowStockBooks")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "采购预警（库存查询）")
    public Result<List<Book>> getLowStockBooks(@RequestParam(defaultValue = "10") int threshold) {
        return Result.success(inventoryService.getLowStockBooks(threshold));
    }

    @GetMapping("/bookInventoryLogs/{bookId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "查看库存日志")
    public Result<List<InventoryLog>> getInventoryLogs(@PathVariable Long bookId) {
        return Result.success(inventoryService.getInventoryLogs(bookId));
    }

    @GetMapping("/auditAllStock")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "库存盘点（全部库存）")
    public Result<List<Book>> auditAllStock() {
        return Result.success(inventoryService.getAllStock());
    }
}
