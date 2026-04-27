package com.lms.borrow.service;

import com.lms.borrow.entity.BookReservation;
import com.lms.borrow.entity.BorrowRecord;
import com.lms.borrow.entity.Fine;
import com.lms.common.dto.reservation.ReservationQueueSummaryDTO;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Borrow service interface
 */
public interface BorrowService {

    void userApplyBorrow(Long userId, Long bookId, Integer days);

    void adminApproveBorrow(Long userId, Long bookId, Integer days);

    List<BorrowRecord> listPendingBorrowApplies();

    void adminApproveApply(Long recordId);

    void adminRejectApply(Long recordId);

    void userApplyRenew(Long userId, Long recordId, Integer extendDays);

    void adminRenew(Long recordId, Integer extendDays);

    List<BorrowRecord> listPendingRenewApplies();

    void adminApproveRenew(Long recordId);

    void adminRejectRenew(Long recordId);

    void userRequestReturn(Long userId, Long recordId);

    void adminConfirmReturn(Long recordId);

    void adminConfirmReturnWithDamage(Long recordId, Boolean damage, String damageDescription, BigDecimal damageFine);

    List<BorrowRecord> listUserRecords(Long userId);

    Map<String, Object> listPendingApplies(String type, Integer page, Integer size);

    Map<String, Object> computeFinePreview(Long recordId, BigDecimal ratePerDay);

    void adminComputeFine(Long recordId, BigDecimal ratePerDay);

    int adminComputeOverdueFines(BigDecimal ratePerDay);

    List<BorrowRecord> listUserFines(Long userId);

    BookReservation reserveBook(Long userId, Long bookId);

    void cancelReservation(Long reservationId, Long userId);

    List<BookReservation> getMyReservations(Long userId);

    List<ReservationQueueSummaryDTO> getActiveReservationSummaries(List<Long> bookIds);

    int expireReadyReservations();

    int reconcilePendingReservations();

    List<Fine> getMyFineRecords(Long userId);

    void payFine(Long fineId, Long userId);

    List<Fine> getAllFines();

    void adminReduceFine(Long fineId, BigDecimal reduceAmount);

    Map<String, Object> adminFineStats();

    boolean hasUnpaidFines(Long userId);
}
