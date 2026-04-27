package com.lms.book.service;

import com.lms.book.entity.Book;
import com.lms.book.entity.BookCopy;
import com.lms.book.entity.InventoryCommandRecord;
import com.lms.book.mapper.BookCopyMapper;
import com.lms.book.mapper.BookMapper;
import com.lms.book.mapper.InventoryCommandRecordMapper;
import com.lms.book.mapper.InventoryLogMapper;
import com.lms.book.service.impl.BorrowInventoryServiceImpl;
import com.lms.common.dto.inventory.InventoryCopyChangeResponse;
import com.lms.common.dto.inventory.InventoryCopyRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class BorrowInventoryServiceIdempotencyTest {

    private final BookMapper bookMapper = mock(BookMapper.class);
    private final BookCopyMapper bookCopyMapper = mock(BookCopyMapper.class);
    private final InventoryLogMapper inventoryLogMapper = mock(InventoryLogMapper.class);
    private final InventoryCommandRecordMapper inventoryCommandRecordMapper = mock(InventoryCommandRecordMapper.class);

    private BorrowInventoryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BorrowInventoryServiceImpl(
                bookMapper,
                bookCopyMapper,
                inventoryLogMapper,
                inventoryCommandRecordMapper
        );
    }

    @Test
    void reserveAvailableCopy_reusesCompletedCommandResult() {
        given(inventoryCommandRecordMapper.selectByOperationId("op-reserve-1"))
                .willReturn(InventoryCommandRecord.builder()
                        .operationId("op-reserve-1")
                        .commandType("RESERVE")
                        .bookId(11L)
                        .copyId(101L)
                        .status("COMPLETED")
                        .previousStatus("AVAILABLE")
                        .currentStatus("RESERVED")
                        .stock(2)
                        .build());

        InventoryCopyChangeResponse response = service.reserveAvailableCopy(InventoryCopyRequest.builder()
                .operationId("op-reserve-1")
                .sourceService("borrow-service")
                .initiatorType("USER")
                .initiatorId(7L)
                .occurredAt(LocalDateTime.now())
                .bookId(11L)
                .reason("BORROW_APPLY_RESERVE")
                .build(), 7L);

        assertThat(response.getOperationId()).isEqualTo("op-reserve-1");
        assertThat(response.getBookId()).isEqualTo(11L);
        assertThat(response.getCopyId()).isEqualTo(101L);
        assertThat(response.getPreviousStatus()).isEqualTo("AVAILABLE");
        assertThat(response.getCurrentStatus()).isEqualTo("RESERVED");
        assertThat(response.getStock()).isEqualTo(2);
        verifyNoInteractions(bookMapper, bookCopyMapper, inventoryLogMapper);
    }

    @Test
    void reserveAvailableCopy_recordsCompletedCommandOnFirstExecution() {
        given(inventoryCommandRecordMapper.selectByOperationId("op-reserve-2")).willReturn(null);
        given(bookMapper.selectBookById(11L))
                .willReturn(book(11L, 2), book(11L, 1));
        given(bookCopyMapper.selectFirstByBookIdAndStatus(11L, "AVAILABLE"))
                .willReturn(BookCopy.builder()
                        .copyId(101L)
                        .bookId(11L)
                        .status("AVAILABLE")
                        .build());
        given(bookCopyMapper.updateStatusIfMatch(101L, "RESERVED", "AVAILABLE")).willReturn(1);
        given(bookMapper.updateStock(11L, -1)).willReturn(1);
        given(inventoryCommandRecordMapper.updateCompleted(org.mockito.ArgumentMatchers.any())).willReturn(1);

        InventoryCopyChangeResponse response = service.reserveAvailableCopy(InventoryCopyRequest.builder()
                .operationId("op-reserve-2")
                .referenceOperationId("origin-op-9")
                .sourceService("borrow-service")
                .initiatorType("USER")
                .initiatorId(7L)
                .occurredAt(LocalDateTime.of(2026, 3, 26, 10, 0))
                .bookId(11L)
                .reason("BORROW_APPLY_RESERVE")
                .build(), 7L);

        ArgumentCaptor<InventoryCommandRecord> insertCaptor = ArgumentCaptor.forClass(InventoryCommandRecord.class);
        ArgumentCaptor<InventoryCommandRecord> updateCaptor = ArgumentCaptor.forClass(InventoryCommandRecord.class);
        verify(inventoryCommandRecordMapper).insert(insertCaptor.capture());
        verify(inventoryCommandRecordMapper).updateCompleted(updateCaptor.capture());

        InventoryCommandRecord inserted = insertCaptor.getValue();
        InventoryCommandRecord updated = updateCaptor.getValue();

        assertThat(inserted.getOperationId()).isEqualTo("op-reserve-2");
        assertThat(inserted.getReferenceOperationId()).isEqualTo("origin-op-9");
        assertThat(inserted.getCommandType()).isEqualTo("RESERVE");
        assertThat(inserted.getSourceService()).isEqualTo("borrow-service");
        assertThat(inserted.getInitiatorType()).isEqualTo("USER");
        assertThat(inserted.getInitiatorId()).isEqualTo(7L);
        assertThat(inserted.getStatus()).isEqualTo("PROCESSING");

        assertThat(updated.getOperationId()).isEqualTo("op-reserve-2");
        assertThat(updated.getStatus()).isEqualTo("COMPLETED");
        assertThat(updated.getCopyId()).isEqualTo(101L);
        assertThat(updated.getPreviousStatus()).isEqualTo("AVAILABLE");
        assertThat(updated.getCurrentStatus()).isEqualTo("RESERVED");
        assertThat(updated.getStock()).isEqualTo(1);

        assertThat(response.getOperationId()).isEqualTo("op-reserve-2");
        assertThat(response.getStock()).isEqualTo(1);
    }

    private Book book(Long bookId, Integer stock) {
        Book book = new Book();
        book.setBookId(bookId);
        book.setStock(stock);
        return book;
    }
}
