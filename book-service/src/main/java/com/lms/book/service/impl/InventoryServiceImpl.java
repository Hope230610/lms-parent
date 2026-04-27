package com.lms.book.service.impl;

import com.lms.book.entity.Book;
import com.lms.book.entity.BookCopy;
import com.lms.book.entity.InventoryLog;
import com.lms.book.mapper.BookCopyMapper;
import com.lms.book.mapper.BookMapper;
import com.lms.book.mapper.InventoryLogMapper;
import com.lms.book.service.InventoryService;
import com.lms.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryServiceImpl implements InventoryService {

    private final BookMapper bookMapper;
    private final BookCopyMapper bookCopyMapper;
    private final InventoryLogMapper inventoryLogMapper;

    @Override
    @Transactional
    public void inbound(Long operatorId, Long bookId, Integer quantity, String reason) {
        if (quantity == null || quantity <= 0) {
            throw new BusinessException(400, "Inbound quantity must be greater than zero");
        }

        Book book = bookMapper.selectBookById(bookId);
        if (book == null) {
            throw new BusinessException(404, "Book not found");
        }

        book.setStock((book.getStock() == null ? 0 : book.getStock()) + quantity);
        book.setUpdateTime(LocalDateTime.now());
        bookMapper.updateBook(book);

        int existingCopies = bookCopyMapper.countByBookId(bookId) == null ? 0 : bookCopyMapper.countByBookId(bookId);
        List<BookCopy> copies = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (int i = 1; i <= quantity; i++) {
            copies.add(BookCopy.builder()
                    .bookId(bookId)
                    .location(String.format("A-%03d-%03d", bookId, existingCopies + i))
                    .status("AVAILABLE")
                    .createTime(now)
                    .updateTime(now)
                    .build());
        }
        if (!copies.isEmpty()) {
            bookCopyMapper.batchInsert(copies);
        }

        inventoryLogMapper.insert(InventoryLog.builder()
                .bookId(bookId)
                .type(1)
                .quantity(quantity)
                .reason(reason)
                .operatorId(operatorId)
                .createTime(now)
                .build());

        log.info("Inventory inbound: book {}, quantity {}", bookId, quantity);
    }

    @Override
    @Transactional
    public void scrap(Long operatorId, Long bookId, Integer quantity, String reason) {
        if (quantity == null || quantity <= 0) {
            throw new BusinessException(400, "Scrap quantity must be greater than zero");
        }

        Book book = bookMapper.selectBookById(bookId);
        if (book == null) {
            throw new BusinessException(404, "Book not found");
        }
        if (book.getStock() == null || book.getStock() < quantity) {
            throw new BusinessException(400, "Insufficient stock");
        }

        List<BookCopy> copies = bookCopyMapper.selectByBookId(bookId);
        int remain = quantity;
        for (BookCopy copy : copies) {
            if (remain == 0) {
                break;
            }
            if ("AVAILABLE".equals(copy.getStatus())) {
                bookCopyMapper.updateStatus(copy.getCopyId(), "SCRAPPED");
                remain--;
            }
        }
        if (remain > 0) {
            throw new BusinessException(400, "Insufficient available copies to scrap");
        }

        book.setStock(book.getStock() - quantity);
        book.setUpdateTime(LocalDateTime.now());
        bookMapper.updateBook(book);

        inventoryLogMapper.insert(InventoryLog.builder()
                .bookId(bookId)
                .type(3)
                .quantity(quantity)
                .reason(reason)
                .operatorId(operatorId)
                .createTime(LocalDateTime.now())
                .build());

        log.info("Inventory scrap: book {}, quantity {}", bookId, quantity);
    }

    @Override
    public List<Book> getLowStockBooks(int threshold) {
        return bookMapper.selectLowStockBooks(threshold);
    }

    @Override
    public List<InventoryLog> getInventoryLogs(Long bookId) {
        return inventoryLogMapper.selectByBookId(bookId);
    }

    @Override
    public List<Book> getAllStock() {
        return bookMapper.selectAllBooks();
    }
}
