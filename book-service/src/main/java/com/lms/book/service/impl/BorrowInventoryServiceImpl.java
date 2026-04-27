package com.lms.book.service.impl;

import com.lms.book.entity.Book;
import com.lms.book.entity.BookCopy;
import com.lms.book.entity.InventoryCommandRecord;
import com.lms.book.entity.InventoryLog;
import com.lms.book.mapper.BookCopyMapper;
import com.lms.book.mapper.BookMapper;
import com.lms.book.mapper.InventoryCommandRecordMapper;
import com.lms.book.mapper.InventoryLogMapper;
import com.lms.book.service.BorrowInventoryService;
import com.lms.common.dto.inventory.InventoryCheckoutRequest;
import com.lms.common.dto.inventory.InventoryCopyChangeResponse;
import com.lms.common.dto.inventory.InventoryCopyRequest;
import com.lms.common.dto.inventory.InventoryReturnRequest;
import com.lms.common.dto.inventory.InventoryRollbackRequest;
import com.lms.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class BorrowInventoryServiceImpl implements BorrowInventoryService {

    private static final String COPY_STATUS_AVAILABLE = "AVAILABLE";
    private static final String COPY_STATUS_RESERVED = "RESERVED";
    private static final String COPY_STATUS_BORROWED = "BORROWED";
    private static final String COPY_STATUS_SCRAPPED = "SCRAPPED";

    private static final String COMMAND_STATUS_PROCESSING = "PROCESSING";
    private static final String COMMAND_STATUS_COMPLETED = "COMPLETED";

    private static final String COMMAND_RESERVE = "RESERVE";
    private static final String COMMAND_CHECKOUT = "CHECKOUT";
    private static final String COMMAND_RELEASE = "RELEASE";
    private static final String COMMAND_RETURN = "RETURN";
    private static final String COMMAND_ROLLBACK_CHECKOUT = "ROLLBACK_CHECKOUT";

    private static final long SYSTEM_OPERATOR_ID = 0L;

    private static final int LOG_TYPE_INBOUND = 1;
    private static final int LOG_TYPE_OUTBOUND = 2;
    private static final int LOG_TYPE_SCRAP = 3;

    private final BookMapper bookMapper;
    private final BookCopyMapper bookCopyMapper;
    private final InventoryLogMapper inventoryLogMapper;
    private final InventoryCommandRecordMapper inventoryCommandRecordMapper;

    @Override
    @Transactional
    public InventoryCopyChangeResponse reserveAvailableCopy(InventoryCopyRequest request, Long operatorId) {
        Long initiatorId = resolveInitiatorId(request.getInitiatorId(), operatorId);
        return executeCommand(
                request.getOperationId(),
                request.getReferenceOperationId(),
                COMMAND_RESERVE,
                request.getBookId(),
                request.getCopyId(),
                request.getReason(),
                request.getSourceService(),
                request.getInitiatorType(),
                initiatorId,
                request.getOccurredAt(),
                () -> {
                    Long bookId = request.getBookId();
                    requireBook(bookId);
                    BookCopy copy = requireCopy(bookId, null, List.of(COPY_STATUS_AVAILABLE));

                    transitionCopy(copy.getCopyId(), COPY_STATUS_RESERVED, COPY_STATUS_AVAILABLE);
                    adjustStock(bookId, -1);
                    return buildResponse(request.getOperationId(), bookId, copy.getCopyId(), COPY_STATUS_AVAILABLE, COPY_STATUS_RESERVED);
                }
        );
    }

    @Override
    @Transactional
    public InventoryCopyChangeResponse checkoutCopy(InventoryCheckoutRequest request, Long operatorId) {
        Long initiatorId = resolveInitiatorId(request.getInitiatorId(), operatorId);
        return executeCommand(
                request.getOperationId(),
                request.getReferenceOperationId(),
                COMMAND_CHECKOUT,
                request.getBookId(),
                request.getCopyId(),
                request.getReason(),
                request.getSourceService(),
                request.getInitiatorType(),
                initiatorId,
                request.getOccurredAt(),
                () -> {
                    Long bookId = request.getBookId();
                    requireBook(bookId);
                    BookCopy copy = resolveCheckoutCopy(bookId, request.getCopyId(), request.isPreferReserved());
                    String previousStatus = copy.getStatus();

                    transitionCopy(copy.getCopyId(), COPY_STATUS_BORROWED, previousStatus);
                    if (COPY_STATUS_AVAILABLE.equals(previousStatus)) {
                        adjustStock(bookId, -1);
                    }
                    insertLog(bookId, LOG_TYPE_OUTBOUND, defaultReason(request.getReason(), "BORROW_CHECKOUT"), initiatorId);
                    return buildResponse(request.getOperationId(), bookId, copy.getCopyId(), previousStatus, COPY_STATUS_BORROWED);
                }
        );
    }

    @Override
    @Transactional
    public InventoryCopyChangeResponse releaseReservedCopy(InventoryCopyRequest request, Long operatorId) {
        Long initiatorId = resolveInitiatorId(request.getInitiatorId(), operatorId);
        return executeCommand(
                request.getOperationId(),
                request.getReferenceOperationId(),
                COMMAND_RELEASE,
                request.getBookId(),
                request.getCopyId(),
                request.getReason(),
                request.getSourceService(),
                request.getInitiatorType(),
                initiatorId,
                request.getOccurredAt(),
                () -> {
                    Long bookId = request.getBookId();
                    requireBook(bookId);
                    BookCopy copy = requireCopy(bookId, request.getCopyId(), List.of(COPY_STATUS_RESERVED));

                    transitionCopy(copy.getCopyId(), COPY_STATUS_AVAILABLE, COPY_STATUS_RESERVED);
                    adjustStock(bookId, 1);
                    return buildResponse(request.getOperationId(), bookId, copy.getCopyId(), COPY_STATUS_RESERVED, COPY_STATUS_AVAILABLE);
                }
        );
    }

    @Override
    @Transactional
    public InventoryCopyChangeResponse confirmReturn(InventoryReturnRequest request, Long operatorId) {
        Long initiatorId = resolveInitiatorId(request.getInitiatorId(), operatorId);
        return executeCommand(
                request.getOperationId(),
                request.getReferenceOperationId(),
                COMMAND_RETURN,
                request.getBookId(),
                request.getCopyId(),
                request.getReason(),
                request.getSourceService(),
                request.getInitiatorType(),
                initiatorId,
                request.getOccurredAt(),
                () -> {
                    Long bookId = request.getBookId();
                    requireBook(bookId);
                    BookCopy copy = requireCopy(bookId, request.getCopyId(), List.of(COPY_STATUS_BORROWED));
                    String targetStatus = request.isDamaged() ? COPY_STATUS_SCRAPPED : COPY_STATUS_AVAILABLE;

                    transitionCopy(copy.getCopyId(), targetStatus, COPY_STATUS_BORROWED);
                    if (request.isDamaged()) {
                        insertLog(bookId, LOG_TYPE_SCRAP, defaultReason(request.getReason(), "BORROW_DAMAGE_RETURN"), initiatorId);
                    } else {
                        adjustStock(bookId, 1);
                        insertLog(bookId, LOG_TYPE_INBOUND, defaultReason(request.getReason(), "BORROW_RETURN"), initiatorId);
                    }

                    return buildResponse(request.getOperationId(), bookId, copy.getCopyId(), COPY_STATUS_BORROWED, targetStatus);
                }
        );
    }

    @Override
    @Transactional
    public InventoryCopyChangeResponse rollbackCheckout(InventoryRollbackRequest request, Long operatorId) {
        Long initiatorId = resolveInitiatorId(request.getInitiatorId(), operatorId);
        return executeCommand(
                request.getOperationId(),
                request.getReferenceOperationId(),
                COMMAND_ROLLBACK_CHECKOUT,
                request.getBookId(),
                request.getCopyId(),
                request.getReason(),
                request.getSourceService(),
                request.getInitiatorType(),
                initiatorId,
                request.getOccurredAt(),
                () -> {
                    Long bookId = request.getBookId();
                    requireBook(bookId);
                    String restoredStatus = normalizeRollbackStatus(request.getPreviousStatus());
                    BookCopy copy = requireCopy(bookId, request.getCopyId(), List.of(COPY_STATUS_BORROWED, restoredStatus));
                    if (!COPY_STATUS_BORROWED.equals(copy.getStatus())) {
                        return buildResponse(request.getOperationId(), bookId, copy.getCopyId(), restoredStatus, restoredStatus);
                    }

                    transitionCopy(copy.getCopyId(), restoredStatus, COPY_STATUS_BORROWED);
                    if (COPY_STATUS_AVAILABLE.equals(restoredStatus)) {
                        adjustStock(bookId, 1);
                    }

                    log.warn("Rolled back checkout, operationId={}, bookId={}, copyId={}, restoredStatus={}, reason={}",
                            request.getOperationId(), bookId, copy.getCopyId(), restoredStatus, request.getReason());
                    return buildResponse(request.getOperationId(), bookId, copy.getCopyId(), COPY_STATUS_BORROWED, restoredStatus);
                }
        );
    }

    private InventoryCopyChangeResponse executeCommand(String operationId,
                                                       String referenceOperationId,
                                                       String commandType,
                                                       Long bookId,
                                                       Long copyId,
                                                       String reason,
                                                       String sourceService,
                                                       String initiatorType,
                                                       Long initiatorId,
                                                       LocalDateTime occurredAt,
                                                       InventoryCommandExecutor executor) {
        String normalizedOperationId = requireOperationId(operationId);
        InventoryCommandRecord existing = inventoryCommandRecordMapper.selectByOperationId(normalizedOperationId);
        if (existing != null) {
            return restoreCompletedResponse(existing);
        }

        LocalDateTime now = LocalDateTime.now();
        InventoryCommandRecord processing = InventoryCommandRecord.builder()
                .operationId(normalizedOperationId)
                .referenceOperationId(normalizeText(referenceOperationId))
                .commandType(commandType)
                .sourceService(normalizeText(sourceService))
                .initiatorType(defaultText(initiatorType, "UNKNOWN"))
                .initiatorId(resolveInitiatorId(initiatorId, null))
                .bookId(bookId)
                .copyId(copyId)
                .reason(normalizeText(reason))
                .occurredAt(occurredAt == null ? now : occurredAt)
                .status(COMMAND_STATUS_PROCESSING)
                .createTime(now)
                .updateTime(now)
                .build();
        log.info("Processing inventory command, operationId={}, referenceOperationId={}, commandType={}, bookId={}, copyId={}",
                normalizedOperationId, processing.getReferenceOperationId(), commandType, bookId, copyId);
        try {
            inventoryCommandRecordMapper.insert(processing);
        } catch (DuplicateKeyException ex) {
            return restoreCompletedResponse(resolveExistingCommand(normalizedOperationId));
        }

        InventoryCopyChangeResponse response = executor.execute();
        int updated = inventoryCommandRecordMapper.updateCompleted(InventoryCommandRecord.builder()
                .operationId(normalizedOperationId)
                .copyId(response.getCopyId())
                .status(COMMAND_STATUS_COMPLETED)
                .previousStatus(response.getPreviousStatus())
                .currentStatus(response.getCurrentStatus())
                .stock(response.getStock())
                .updateTime(LocalDateTime.now())
                .build());
        if (updated <= 0) {
            throw new BusinessException(500, "Failed to persist inventory command result");
        }

        return response;
    }

    private InventoryCopyChangeResponse restoreCompletedResponse(InventoryCommandRecord existing) {
        if (existing == null) {
            throw new BusinessException(409, "Inventory command state is unavailable");
        }
        if (!COMMAND_STATUS_COMPLETED.equals(existing.getStatus())) {
            throw new BusinessException(409, "Inventory command is already processing");
        }

        log.info("Reused completed inventory command, operationId={}, referenceOperationId={}, commandType={}",
                existing.getOperationId(), existing.getReferenceOperationId(), existing.getCommandType());
        return InventoryCopyChangeResponse.builder()
                .operationId(existing.getOperationId())
                .bookId(existing.getBookId())
                .copyId(existing.getCopyId())
                .previousStatus(existing.getPreviousStatus())
                .currentStatus(existing.getCurrentStatus())
                .stock(existing.getStock())
                .build();
    }

    private InventoryCommandRecord resolveExistingCommand(String operationId) {
        InventoryCommandRecord existing = inventoryCommandRecordMapper.selectByOperationId(operationId);
        if (existing == null) {
            throw new BusinessException(409, "Inventory command is already processing");
        }
        log.info("Inventory command already exists, operationId={}, referenceOperationId={}, status={}",
                existing.getOperationId(), existing.getReferenceOperationId(), existing.getStatus());
        return existing;
    }

    private BookCopy resolveCheckoutCopy(Long bookId, Long copyId, boolean preferReserved) {
        if (copyId != null) {
            return requireCopy(bookId, copyId, List.of(COPY_STATUS_RESERVED, COPY_STATUS_AVAILABLE));
        }

        if (preferReserved) {
            BookCopy reservedCopy = bookCopyMapper.selectFirstByBookIdAndStatus(bookId, COPY_STATUS_RESERVED);
            if (reservedCopy != null) {
                return reservedCopy;
            }
        }

        BookCopy availableCopy = bookCopyMapper.selectFirstByBookIdAndStatus(bookId, COPY_STATUS_AVAILABLE);
        if (availableCopy != null) {
            return availableCopy;
        }

        throw new BusinessException(409, "No borrowable copy available");
    }

    private BookCopy requireCopy(Long bookId, Long copyId, List<String> candidateStatuses) {
        if (copyId != null) {
            BookCopy copy = bookCopyMapper.selectById(copyId);
            if (copy == null || !bookId.equals(copy.getBookId())) {
                throw new BusinessException(404, "Copy not found");
            }
            if (!candidateStatuses.contains(copy.getStatus())) {
                throw new BusinessException(409, "Copy status transition failed");
            }
            return copy;
        }

        for (String candidateStatus : candidateStatuses) {
            BookCopy copy = bookCopyMapper.selectFirstByBookIdAndStatus(bookId, candidateStatus);
            if (copy != null) {
                return copy;
            }
        }
        throw new BusinessException(409, "No matching copy found");
    }

    private Book requireBook(Long bookId) {
        Book book = bookMapper.selectBookById(bookId);
        if (book == null) {
            throw new BusinessException(404, "Book not found");
        }
        return book;
    }

    private void transitionCopy(Long copyId, String targetStatus, String expectedStatus) {
        Integer updated = bookCopyMapper.updateStatusIfMatch(copyId, targetStatus, expectedStatus);
        if (updated == null || updated <= 0) {
            throw new BusinessException(409, "Copy status transition failed");
        }
    }

    private void adjustStock(Long bookId, int delta) {
        if (delta == 0) {
            return;
        }
        if (bookMapper.updateStock(bookId, delta) == 0) {
            throw new BusinessException(409, "Failed to adjust book stock");
        }
    }

    private void insertLog(Long bookId, int type, String reason, Long operatorId) {
        inventoryLogMapper.insert(InventoryLog.builder()
                .bookId(bookId)
                .type(type)
                .quantity(1)
                .reason(reason)
                .operatorId(resolveInitiatorId(null, operatorId))
                .createTime(LocalDateTime.now())
                .build());
    }

    private InventoryCopyChangeResponse buildResponse(String operationId,
                                                      Long bookId,
                                                      Long copyId,
                                                      String previousStatus,
                                                      String currentStatus) {
        Book book = bookMapper.selectBookById(bookId);
        return InventoryCopyChangeResponse.builder()
                .operationId(operationId)
                .bookId(bookId)
                .copyId(copyId)
                .previousStatus(previousStatus)
                .currentStatus(currentStatus)
                .stock(book == null ? null : book.getStock())
                .build();
    }

    private String defaultReason(String reason, String fallbackReason) {
        return reason == null || reason.isBlank() ? fallbackReason : reason;
    }

    private String normalizeRollbackStatus(String previousStatus) {
        if (COPY_STATUS_AVAILABLE.equals(previousStatus) || COPY_STATUS_RESERVED.equals(previousStatus)) {
            return previousStatus;
        }
        throw new BusinessException(400, "Unsupported rollback status");
    }

    private String requireOperationId(String operationId) {
        String normalized = normalizeText(operationId);
        if (normalized == null) {
            throw new BusinessException(400, "operationId is required");
        }
        return normalized;
    }

    private Long resolveInitiatorId(Long requestInitiatorId, Long operatorId) {
        if (requestInitiatorId != null) {
            return requestInitiatorId;
        }
        if (operatorId != null) {
            return operatorId;
        }
        return SYSTEM_OPERATOR_ID;
    }

    private String defaultText(String value, String fallback) {
        String normalized = normalizeText(value);
        return normalized == null ? fallback : normalized;
    }

    private String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @FunctionalInterface
    private interface InventoryCommandExecutor {
        InventoryCopyChangeResponse execute();
    }
}
