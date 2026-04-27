package com.lms.borrow.service;

import com.lms.borrow.entity.Book;
import com.lms.borrow.entity.BookReservation;
import com.lms.borrow.entity.BorrowRecord;
import com.lms.borrow.feign.BookFeignClient;
import com.lms.borrow.feign.UserFeignClient;
import com.lms.borrow.mapper.BookMapper;
import com.lms.borrow.mapper.BookReservationMapper;
import com.lms.borrow.mapper.BorrowRecordMapper;
import com.lms.borrow.mapper.FineMapper;
import com.lms.borrow.service.impl.BorrowServiceImpl;
import com.lms.common.dto.inventory.InventoryCopyChangeResponse;
import com.lms.common.dto.inventory.InventoryCopyRequest;
import com.lms.common.dto.inventory.InventoryReturnRequest;
import com.lms.common.dto.user.BorrowEligibilityUserDTO;
import com.lms.common.result.Result;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class BorrowServiceInventorySyncTest {

    private final BorrowRecordMapper borrowRecordMapper = mock(BorrowRecordMapper.class);
    private final BookReservationMapper reservationMapper = mock(BookReservationMapper.class);
    private final FineMapper fineMapper = mock(FineMapper.class);
    private final BookMapper bookMapper = mock(BookMapper.class);
    private final BookFeignClient bookFeignClient = mock(BookFeignClient.class);
    private final UserFeignClient userFeignClient = mock(UserFeignClient.class);

    private BorrowServiceImpl borrowService;

    @BeforeEach
    void setUp() {
        borrowService = new BorrowServiceImpl(
                borrowRecordMapper,
                reservationMapper,
                fineMapper,
                bookMapper,
                bookFeignClient,
                userFeignClient
        );

        ReflectionTestUtils.setField(borrowService, "maxBorrowDays", 30);
        ReflectionTestUtils.setField(borrowService, "maxRenewTimes", 2);
        ReflectionTestUtils.setField(borrowService, "maxBorrowCount", 5);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void userApplyBorrow_reservesCopyThroughBookService() {
        given(userFeignClient.getBorrowEligibilityUser(7L)).willReturn(Result.success(activeUser(7L)));
        given(fineMapper.selectList(any())).willReturn(List.of());
        given(borrowRecordMapper.countActiveBorrowByUserAndBook(7L, 11L)).willReturn(0);
        given(borrowRecordMapper.selectOutstandingByUserId(7L)).willReturn(List.of());
        given(bookMapper.selectById(11L)).willReturn(book(11L));
        given(bookFeignClient.reservePendingBorrow(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-reserve-op")
                        .bookId(11L)
                        .copyId(101L)
                        .previousStatus("AVAILABLE")
                        .currentStatus("RESERVED")
                        .stock(2)
                        .build()
        ));

        borrowService.userApplyBorrow(7L, 11L, 21);

        ArgumentCaptor<InventoryCopyRequest> requestCaptor = ArgumentCaptor.forClass(InventoryCopyRequest.class);
        verify(bookFeignClient).reservePendingBorrow(requestCaptor.capture());

        ArgumentCaptor<BorrowRecord> recordCaptor = ArgumentCaptor.forClass(BorrowRecord.class);
        verify(borrowRecordMapper).insert(recordCaptor.capture());

        InventoryCopyRequest request = requestCaptor.getValue();
        BorrowRecord record = recordCaptor.getValue();
        assertThat(request.getOperationId()).startsWith("borrow-reserve-");
        assertThat(request.getSourceService()).isEqualTo("borrow-service");
        assertThat(request.getInitiatorType()).isEqualTo("USER");
        assertThat(request.getInitiatorId()).isEqualTo(7L);
        assertThat(request.getOccurredAt()).isNotNull();
        assertThat(record.getUserId()).isEqualTo(7L);
        assertThat(record.getBookId()).isEqualTo(11L);
        assertThat(record.getCopyId()).isEqualTo(101L);
        assertThat(record.getStatus()).isEqualTo(9);
        assertThat(record.getApplyStatus()).isEqualTo(0);
        assertThat(record.getReturnDate()).isEqualTo(LocalDate.now().plusDays(21));
    }

    @Test
    void adminConfirmReturn_updatesInventoryThroughBookService() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                99L,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        ));

        BorrowRecord record = new BorrowRecord();
        record.setBorrowRecordId(88L);
        record.setUserId(7L);
        record.setBookId(11L);
        record.setCopyId(101L);
        record.setBorrowDate(LocalDate.now().minusDays(7));
        record.setReturnDate(LocalDate.now().plusDays(7));
        record.setStatus(0);
        record.setApplyStatus(1);

        given(borrowRecordMapper.selectById(88L)).willReturn(record);
        given(bookFeignClient.confirmReturn(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-return-op")
                        .bookId(11L)
                        .copyId(101L)
                        .previousStatus("BORROWED")
                        .currentStatus("AVAILABLE")
                        .stock(3)
                        .build()
        ));

        borrowService.adminConfirmReturn(88L);

        ArgumentCaptor<BorrowRecord> recordCaptor = ArgumentCaptor.forClass(BorrowRecord.class);
        ArgumentCaptor<InventoryReturnRequest> requestCaptor = ArgumentCaptor.forClass(InventoryReturnRequest.class);
        verify(borrowRecordMapper).updateById(recordCaptor.capture());
        verify(bookFeignClient).confirmReturn(requestCaptor.capture());

        InventoryReturnRequest request = requestCaptor.getValue();
        BorrowRecord updated = recordCaptor.getValue();
        assertThat(request.getOperationId()).startsWith("borrow-return-");
        assertThat(request.getSourceService()).isEqualTo("borrow-service");
        assertThat(request.getInitiatorType()).isEqualTo("ADMIN");
        assertThat(request.getInitiatorId()).isEqualTo(99L);
        assertThat(request.getOccurredAt()).isNotNull();
        assertThat(updated.getStatus()).isEqualTo(1);
        assertThat(updated.getActualReturnDate()).isEqualTo(LocalDate.now());
        assertThat(updated.getFineAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void adminConfirmReturn_promotesPendingReservationToReady() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                99L,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        ));

        BorrowRecord record = new BorrowRecord();
        record.setBorrowRecordId(88L);
        record.setUserId(7L);
        record.setBookId(11L);
        record.setCopyId(101L);
        record.setBorrowDate(LocalDate.now().minusDays(7));
        record.setReturnDate(LocalDate.now().plusDays(7));
        record.setStatus(0);
        record.setApplyStatus(1);

        BookReservation pendingReservation = new BookReservation();
        pendingReservation.setBookReservationId(501L);
        pendingReservation.setBookId(11L);
        pendingReservation.setUserId(8L);
        pendingReservation.setStatus("PENDING");
        pendingReservation.setReservationDate(LocalDateTime.now().minusDays(1));

        given(borrowRecordMapper.selectById(88L)).willReturn(record);
        given(bookFeignClient.confirmReturn(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-return-op")
                        .bookId(11L)
                        .copyId(101L)
                        .previousStatus("BORROWED")
                        .currentStatus("AVAILABLE")
                        .stock(3)
                        .build()
        ));
        given(reservationMapper.selectFirstPendingByBookId(11L)).willReturn(pendingReservation, (BookReservation) null);
        given(bookFeignClient.reservePendingBorrow(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-reserve-op")
                        .bookId(11L)
                        .copyId(202L)
                        .previousStatus("AVAILABLE")
                        .currentStatus("RESERVED")
                        .stock(2)
                        .build()
        ));
        given(reservationMapper.promoteToReady(anyLong(), anyLong(), any(LocalDateTime.class), any(LocalDateTime.class))).willReturn(1);

        borrowService.adminConfirmReturn(88L);

        verify(reservationMapper).promoteToReady(anyLong(), anyLong(), any(LocalDateTime.class), any(LocalDateTime.class));
    }

    @Test
    void userApplyBorrow_failureTriggersCompensationReleaseWithReferenceOperationId() {
        given(userFeignClient.getBorrowEligibilityUser(7L)).willReturn(Result.success(activeUser(7L)));
        given(fineMapper.selectList(any())).willReturn(List.of());
        given(borrowRecordMapper.countActiveBorrowByUserAndBook(7L, 11L)).willReturn(0);
        given(borrowRecordMapper.selectOutstandingByUserId(7L)).willReturn(List.of());
        given(bookMapper.selectById(11L)).willReturn(book(11L));
        given(bookFeignClient.reservePendingBorrow(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-reserve-op")
                        .bookId(11L)
                        .copyId(101L)
                        .previousStatus("AVAILABLE")
                        .currentStatus("RESERVED")
                        .stock(2)
                        .build()
        ));
        given(bookFeignClient.releaseReservedCopy(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-release-op")
                        .bookId(11L)
                        .copyId(101L)
                        .previousStatus("RESERVED")
                        .currentStatus("AVAILABLE")
                        .stock(3)
                        .build()
        ));
        org.mockito.Mockito.doThrow(new RuntimeException("db insert failed"))
                .when(borrowRecordMapper).insert(any(BorrowRecord.class));

        assertThatThrownBy(() -> borrowService.userApplyBorrow(7L, 11L, 21))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("db insert failed");

        ArgumentCaptor<InventoryCopyRequest> compensateCaptor = ArgumentCaptor.forClass(InventoryCopyRequest.class);
        verify(bookFeignClient).releaseReservedCopy(compensateCaptor.capture());
        InventoryCopyRequest compensateRequest = compensateCaptor.getValue();
        assertThat(compensateRequest.getOperationId()).startsWith("borrow-compensate-release-");
        assertThat(compensateRequest.getReferenceOperationId()).isEqualTo("book-reserve-op");
        assertThat(compensateRequest.getInitiatorType()).isEqualTo("SYSTEM");
        assertThat(compensateRequest.getInitiatorId()).isEqualTo(0L);
    }

    @Test
    void userApplyBorrow_usesReadyReservationCopyWithoutNewReserve() {
        given(userFeignClient.getBorrowEligibilityUser(7L)).willReturn(Result.success(activeUser(7L)));
        given(fineMapper.selectList(any())).willReturn(List.of());
        given(borrowRecordMapper.countActiveBorrowByUserAndBook(7L, 11L)).willReturn(0);
        given(borrowRecordMapper.selectOutstandingByUserId(7L)).willReturn(List.of());
        given(bookMapper.selectById(11L)).willReturn(book(11L));

        BookReservation readyReservation = new BookReservation();
        readyReservation.setBookReservationId(301L);
        readyReservation.setUserId(7L);
        readyReservation.setBookId(11L);
        readyReservation.setCopyId(201L);
        readyReservation.setStatus("READY");
        given(reservationMapper.selectReadyReservationByUserAndBook(7L, 11L)).willReturn(readyReservation);
        given(reservationMapper.markCompleted(anyLong(), any(LocalDateTime.class))).willReturn(1);

        borrowService.userApplyBorrow(7L, 11L, 21);

        ArgumentCaptor<BorrowRecord> recordCaptor = ArgumentCaptor.forClass(BorrowRecord.class);
        verify(borrowRecordMapper).insert(recordCaptor.capture());
        verify(reservationMapper).markCompleted(anyLong(), any(LocalDateTime.class));
        verify(bookFeignClient, never()).reservePendingBorrow(any());
        assertThat(recordCaptor.getValue().getCopyId()).isEqualTo(201L);
    }

    @Test
    void cancelReservation_readyReservationReleasesCopyAndPromotesNextPending() {
        BookReservation readyReservation = new BookReservation();
        readyReservation.setBookReservationId(601L);
        readyReservation.setUserId(7L);
        readyReservation.setBookId(11L);
        readyReservation.setCopyId(301L);
        readyReservation.setStatus("READY");

        BookReservation pendingReservation = new BookReservation();
        pendingReservation.setBookReservationId(602L);
        pendingReservation.setUserId(8L);
        pendingReservation.setBookId(11L);
        pendingReservation.setStatus("PENDING");
        pendingReservation.setReservationDate(LocalDateTime.now().minusHours(2));

        given(reservationMapper.selectById(601L)).willReturn(readyReservation);
        given(reservationMapper.markCancelled(anyLong(), any(LocalDateTime.class))).willReturn(1);
        given(bookFeignClient.releaseReservedCopy(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-release-op")
                        .bookId(11L)
                        .copyId(301L)
                        .previousStatus("RESERVED")
                        .currentStatus("AVAILABLE")
                        .stock(2)
                        .build()
        ));
        given(reservationMapper.selectFirstPendingByBookId(11L)).willReturn(pendingReservation, (BookReservation) null);
        given(bookFeignClient.reservePendingBorrow(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-ready-op")
                        .bookId(11L)
                        .copyId(302L)
                        .previousStatus("AVAILABLE")
                        .currentStatus("RESERVED")
                        .stock(1)
                        .build()
        ));
        given(reservationMapper.promoteToReady(anyLong(), anyLong(), any(LocalDateTime.class), any(LocalDateTime.class))).willReturn(1);

        borrowService.cancelReservation(601L, 7L);

        verify(bookFeignClient).releaseReservedCopy(any());
        verify(reservationMapper).promoteToReady(anyLong(), anyLong(), any(LocalDateTime.class), any(LocalDateTime.class));
    }

    @Test
    void expireReadyReservations_releasesExpiredCopyAndPromotesNextPending() {
        BookReservation readyReservation = new BookReservation();
        readyReservation.setBookReservationId(701L);
        readyReservation.setUserId(7L);
        readyReservation.setBookId(11L);
        readyReservation.setCopyId(401L);
        readyReservation.setStatus("READY");
        readyReservation.setExpiryDate(LocalDateTime.now().minusMinutes(1));

        BookReservation pendingReservation = new BookReservation();
        pendingReservation.setBookReservationId(702L);
        pendingReservation.setUserId(8L);
        pendingReservation.setBookId(11L);
        pendingReservation.setStatus("PENDING");
        pendingReservation.setReservationDate(LocalDateTime.now().minusHours(3));

        given(reservationMapper.selectReadyToExpire(any(LocalDateTime.class))).willReturn(List.of(readyReservation));
        given(reservationMapper.markExpired(701L)).willReturn(1);
        given(bookFeignClient.releaseReservedCopy(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-expire-release-op")
                        .bookId(11L)
                        .copyId(401L)
                        .previousStatus("RESERVED")
                        .currentStatus("AVAILABLE")
                        .stock(2)
                        .build()
        ));
        given(reservationMapper.selectFirstPendingByBookId(11L)).willReturn(pendingReservation, (BookReservation) null);
        given(bookFeignClient.reservePendingBorrow(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-expire-ready-op")
                        .bookId(11L)
                        .copyId(402L)
                        .previousStatus("AVAILABLE")
                        .currentStatus("RESERVED")
                        .stock(1)
                        .build()
        ));
        given(reservationMapper.promoteToReady(anyLong(), anyLong(), any(LocalDateTime.class), any(LocalDateTime.class))).willReturn(1);

        int expired = borrowService.expireReadyReservations();

        assertThat(expired).isEqualTo(1);
        verify(bookFeignClient).releaseReservedCopy(any());
        verify(reservationMapper).promoteToReady(anyLong(), anyLong(), any(LocalDateTime.class), any(LocalDateTime.class));
    }

    @Test
    void adminApproveBorrow_failureTriggersRollbackWithReferenceOperationId() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                99L,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        ));
        given(userFeignClient.getBorrowEligibilityUser(7L)).willReturn(Result.success(activeUser(7L)));
        given(fineMapper.selectList(any())).willReturn(List.of());
        given(borrowRecordMapper.countActiveBorrowByUserAndBook(7L, 11L)).willReturn(0);
        given(borrowRecordMapper.selectOutstandingByUserId(7L)).willReturn(List.of());
        given(bookMapper.selectById(11L)).willReturn(book(11L));
        given(bookFeignClient.checkoutCopy(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-checkout-op")
                        .bookId(11L)
                        .copyId(101L)
                        .previousStatus("AVAILABLE")
                        .currentStatus("BORROWED")
                        .stock(2)
                        .build()
        ));
        given(bookFeignClient.rollbackCheckout(any())).willReturn(Result.success(
                InventoryCopyChangeResponse.builder()
                        .operationId("book-rollback-op")
                        .bookId(11L)
                        .copyId(101L)
                        .previousStatus("BORROWED")
                        .currentStatus("AVAILABLE")
                        .stock(3)
                        .build()
        ));
        org.mockito.Mockito.doThrow(new RuntimeException("insert failed"))
                .when(borrowRecordMapper).insert(any(BorrowRecord.class));

        assertThatThrownBy(() -> borrowService.adminApproveBorrow(7L, 11L, 30))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("insert failed");

        ArgumentCaptor<com.lms.common.dto.inventory.InventoryRollbackRequest> rollbackCaptor =
                ArgumentCaptor.forClass(com.lms.common.dto.inventory.InventoryRollbackRequest.class);
        verify(bookFeignClient).rollbackCheckout(rollbackCaptor.capture());
        com.lms.common.dto.inventory.InventoryRollbackRequest rollbackRequest = rollbackCaptor.getValue();
        assertThat(rollbackRequest.getOperationId()).startsWith("borrow-compensate-rollback-checkout-");
        assertThat(rollbackRequest.getReferenceOperationId()).isEqualTo("book-checkout-op");
        assertThat(rollbackRequest.getInitiatorType()).isEqualTo("ADMIN");
        assertThat(rollbackRequest.getInitiatorId()).isEqualTo(99L);
    }

    private BorrowEligibilityUserDTO activeUser(Long userId) {
        return BorrowEligibilityUserDTO.builder()
                .userId(userId)
                .status(1)
                .emailVerified(1)
                .role("USER")
                .build();
    }

    private Book book(Long bookId) {
        Book book = new Book();
        book.setBookId(bookId);
        book.setDeleted(0);
        return book;
    }
}
