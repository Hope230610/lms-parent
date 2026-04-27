package com.lms.book.service;

import com.lms.book.entity.Book;
import com.lms.book.entity.InventoryLog;

import java.util.List;

public interface InventoryService {

    void inbound(Long operatorId, Long bookId, Integer quantity, String reason);

    void scrap(Long operatorId, Long bookId, Integer quantity, String reason);

    List<Book> getLowStockBooks(int threshold);

    List<InventoryLog> getInventoryLogs(Long bookId);

    List<Book> getAllStock();
}
