package com.lms.book.service;

import com.lms.common.dto.inventory.InventoryCheckoutRequest;
import com.lms.common.dto.inventory.InventoryCopyChangeResponse;
import com.lms.common.dto.inventory.InventoryCopyRequest;
import com.lms.common.dto.inventory.InventoryReturnRequest;
import com.lms.common.dto.inventory.InventoryRollbackRequest;

public interface BorrowInventoryService {

    InventoryCopyChangeResponse reserveAvailableCopy(InventoryCopyRequest request, Long operatorId);

    InventoryCopyChangeResponse checkoutCopy(InventoryCheckoutRequest request, Long operatorId);

    InventoryCopyChangeResponse releaseReservedCopy(InventoryCopyRequest request, Long operatorId);

    InventoryCopyChangeResponse confirmReturn(InventoryReturnRequest request, Long operatorId);

    InventoryCopyChangeResponse rollbackCheckout(InventoryRollbackRequest request, Long operatorId);
}
