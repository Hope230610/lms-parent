package com.lms.borrow.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lms.borrow.entity.Book;
import com.lms.borrow.entity.BookReservation;
import com.lms.borrow.entity.BorrowRecord;
import com.lms.borrow.entity.Fine;
import com.lms.borrow.feign.BookFeignClient;
import com.lms.borrow.feign.UserFeignClient;
import com.lms.borrow.mapper.BookMapper;
import com.lms.borrow.mapper.BookReservationMapper;
import com.lms.borrow.mapper.BorrowRecordMapper;
import com.lms.borrow.mapper.FineMapper;
import com.lms.borrow.service.BorrowService;
import com.lms.common.constant.Constants;
import com.lms.common.dto.inventory.InventoryCheckoutRequest;
import com.lms.common.dto.inventory.InventoryCopyChangeResponse;
import com.lms.common.dto.inventory.InventoryCopyRequest;
import com.lms.common.dto.inventory.InventoryReturnRequest;
import com.lms.common.dto.inventory.InventoryRollbackRequest;
import com.lms.common.dto.reservation.ReservationQueueSummaryDTO;
import com.lms.common.dto.user.BorrowEligibilityUserDTO;
import com.lms.common.exception.BusinessException;
import com.lms.common.result.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class BorrowServiceImpl implements BorrowService {

    private static final int USER_STATUS_ACTIVE = Constants.UserStatus.NORMAL;

    private static final int STATUS_BORROWING = 0;
    private static final int STATUS_RETURNED = 1;
    private static final int STATUS_PENDING_BORROW = 9;
    private static final int STATUS_BORROW_REJECTED = 10;

    private static final int APPLY_PENDING = 0;
    private static final int APPLY_APPROVED = 1;
    private static final int APPLY_REJECTED = 2;

    private static final int DEFAULT_BORROW_DAYS = 30;
    private static final int DEFAULT_RENEW_DAYS = 15;
    private static final int MIN_BORROW_DAYS = 1;
    private static final int MAX_BORROW_DAYS = 180;
    private static final int MIN_RENEW_DAYS = 1;
    private static final int MAX_RENEW_DAYS = 60;

    private static final String RESERVATION_STATUS_PENDING = Constants.ReservationStatus.PENDING;
    private static final String RESERVATION_STATUS_READY = Constants.ReservationStatus.READY;
    private static final String RESERVATION_STATUS_EXPIRED = Constants.ReservationStatus.EXPIRED;
    private static final String RESERVATION_STATUS_CANCELLED = Constants.ReservationStatus.CANCELLED;
    private static final String RESERVATION_STATUS_COMPLETED = Constants.ReservationStatus.COMPLETED;
    private static final String LEGACY_RESERVATION_STATUS_NOTIFIED = "NOTIFIED";

    private static final String FINE_STATUS_UNPAID = "UNPAID";
    private static final String FINE_STATUS_PAID = "PAID";
    private static final String FINE_REASON_OVERDUE = "OVERDUE";
    private static final String FINE_REASON_OVERDUE_AND_DAMAGE = "OVERDUE_AND_DAMAGE";
    private static final String INVENTORY_SOURCE_SERVICE = "borrow-service";
    private static final String INITIATOR_TYPE_USER = "USER";
    private static final String INITIATOR_TYPE_ADMIN = "ADMIN";
    private static final String INITIATOR_TYPE_SYSTEM = "SYSTEM";
    private static final long SYSTEM_INITIATOR_ID = 0L;

    private final BorrowRecordMapper borrowRecordMapper;
    private final BookReservationMapper reservationMapper;
    private final FineMapper fineMapper;
    private final BookMapper bookMapper;
    private final BookFeignClient bookFeignClient;
    private final UserFeignClient userFeignClient;

    @Value("${borrow.max-borrow-days:30}")
    private int maxBorrowDays;

    @Value("${borrow.max-renew-times:2}")
    private int maxRenewTimes;

    @Value("${borrow.max-borrow-count:5}")
    private int maxBorrowCount;

    @Value("${borrow.reservation-days:3}")
    private int reservationDays;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void userApplyBorrow(Long userId, Long bookId, Integer days) {
        requireUser(userId);
        requireActiveUser(userId, true);
        requireBorrowAllowed(userId, bookId);
        requireBook(bookId);

        BookReservation readyReservation = reservationMapper.selectReadyReservationByUserAndBook(userId, bookId);
        InventoryCopyChangeResponse reservedCopy = null;
        Long copyId;
        if (readyReservation != null && readyReservation.getCopyId() != null) {
            copyId = readyReservation.getCopyId();
        } else {
            reservedCopy = reservePendingBorrowCopy(
                    bookId,
                    readyReservation == null ? "BORROW_APPLY_RESERVE" : "BORROW_APPLY_RESERVE_READY_FALLBACK",
                    userActor(userId)
            );
            copyId = reservedCopy.getCopyId();
        }

        LocalDateTime now = LocalDateTime.now();
        BorrowRecord record = new BorrowRecord();
        record.setUserId(userId);
        record.setBookId(bookId);
        record.setCopyId(copyId);
        record.setReturnDate(LocalDate.now().plusDays(resolveBorrowDays(days)));
        record.setStatus(STATUS_PENDING_BORROW);
        record.setApplyStatus(APPLY_PENDING);
        record.setRenewCount(0);
        record.setCreateTime(now);
        record.setUpdateTime(now);
        try {
            borrowRecordMapper.insert(record);
            if (readyReservation != null) {
                completeReservation(readyReservation, now);
            }
        } catch (RuntimeException ex) {
            if (reservedCopy != null) {
                compensateReserveRollback(bookId, reservedCopy.getCopyId(), "BORROW_APPLY_COMPENSATE_RELEASE",
                        systemActor(), reservedCopy.getOperationId());
                safelyPromotePendingReservations(bookId, "borrow-apply-compensation");
            }
            throw ex;
        }

        log.info("Borrow application created, recordId={}, userId={}, bookId={}, copyId={}",
                record.getBorrowRecordId(), userId, bookId, copyId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminApproveBorrow(Long userId, Long bookId, Integer days) {
        requireActiveUser(userId, false);
        requireBorrowAllowed(userId, bookId);
        requireBook(bookId);

        BookReservation readyReservation = reservationMapper.selectReadyReservationByUserAndBook(userId, bookId);
        Long preferredCopyId = readyReservation == null ? null : readyReservation.getCopyId();
        boolean preferReserved = preferredCopyId != null;
        InventoryCopyChangeResponse checkout = checkoutBorrowCopy(
                bookId,
                preferredCopyId,
                preferReserved,
                readyReservation == null ? "ADMIN_DIRECT_BORROW" : "ADMIN_DIRECT_BORROW_FROM_RESERVATION",
                currentActor()
        );

        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        BorrowRecord record = new BorrowRecord();
        record.setUserId(userId);
        record.setBookId(bookId);
        record.setCopyId(checkout.getCopyId());
        record.setBorrowDate(today);
        record.setReturnDate(today.plusDays(resolveBorrowDays(days)));
        record.setStatus(STATUS_BORROWING);
        record.setApplyStatus(APPLY_APPROVED);
        record.setRenewCount(0);
        record.setCreateTime(now);
        record.setUpdateTime(now);
        try {
            borrowRecordMapper.insert(record);
            if (readyReservation != null) {
                completeReservation(readyReservation, now);
            }
        } catch (RuntimeException ex) {
            compensateCheckoutRollback(bookId, checkout.getCopyId(), checkout.getPreviousStatus(),
                    "ADMIN_DIRECT_BORROW_COMPENSATE", currentActor(), checkout.getOperationId());
            if (readyReservation == null && "AVAILABLE".equals(checkout.getPreviousStatus())) {
                safelyPromotePendingReservations(bookId, "admin-direct-borrow-compensation");
            }
            throw ex;
        }

        log.info("Direct borrow approved, recordId={}, userId={}, bookId={}, copyId={}",
                record.getBorrowRecordId(), userId, bookId, checkout.getCopyId());
    }

    @Override
    public List<BorrowRecord> listPendingBorrowApplies() {
        return borrowRecordMapper.selectPendingBorrowApplies();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminApproveApply(Long recordId) {
        BorrowRecord record = requireBorrowRecord(recordId);
        if (!isBorrowApplyPending(record)) {
            throw new BusinessException(400, "Borrow application is not pending");
        }

        LocalDate today = LocalDate.now();
        record.setBorrowDate(today);
        if (record.getReturnDate() == null) {
            record.setReturnDate(today.plusDays(Math.min(maxBorrowDays, DEFAULT_BORROW_DAYS)));
        }
        record.setStatus(STATUS_BORROWING);
        record.setApplyStatus(APPLY_APPROVED);
        record.setUpdateTime(LocalDateTime.now());
        borrowRecordMapper.updateById(record);

        InventoryCopyChangeResponse checkout = checkoutBorrowCopy(record.getBookId(), record.getCopyId(), true, "BORROW_APPROVE", currentActor());
        if (record.getCopyId() == null || !checkout.getCopyId().equals(record.getCopyId())) {
            try {
                record.setCopyId(checkout.getCopyId());
                borrowRecordMapper.updateById(record);
            } catch (RuntimeException ex) {
                compensateCheckoutRollback(record.getBookId(), checkout.getCopyId(), checkout.getPreviousStatus(),
                        "BORROW_APPROVE_COMPENSATE", currentActor(), checkout.getOperationId());
                if ("AVAILABLE".equals(checkout.getPreviousStatus())) {
                    safelyPromotePendingReservations(record.getBookId(), "borrow-approve-compensation");
                }
                throw ex;
            }
        }

        log.info("Borrow application approved, recordId={}, copyId={}", recordId, checkout.getCopyId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminRejectApply(Long recordId) {
        BorrowRecord record = requireBorrowRecord(recordId);
        if (!isBorrowApplyPending(record)) {
            throw new BusinessException(400, "Borrow application is not pending");
        }

        record.setStatus(STATUS_BORROW_REJECTED);
        record.setApplyStatus(APPLY_REJECTED);
        record.setUpdateTime(LocalDateTime.now());
        borrowRecordMapper.updateById(record);
        InventoryCopyChangeResponse released = releaseReservedCopy(
                record.getBookId(),
                record.getCopyId(),
                "BORROW_REJECT_RELEASE",
                currentActor()
        );
        if (released != null && "AVAILABLE".equals(released.getCurrentStatus())) {
            safelyPromotePendingReservations(record.getBookId(), "borrow-reject-release");
        }

        log.info("Borrow application rejected, recordId={}", recordId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void userApplyRenew(Long userId, Long recordId, Integer extendDays) {
        requireUser(userId);
        BorrowRecord record = requireBorrowRecord(recordId);
        if (!userId.equals(record.getUserId())) {
            throw new BusinessException(403, "You can only renew your own borrow record");
        }
        ensureRenewable(record);

        List<BookReservation> reservations = reservationMapper.selectActiveByBookId(record.getBookId());
        if (!reservations.isEmpty()) {
            throw new BusinessException(400, "Book has pending reservations and cannot be renewed");
        }

        record.setRenewApplyDays(resolveRenewDays(extendDays));
        record.setRenewApplyStatus(APPLY_PENDING);
        record.setUpdateTime(LocalDateTime.now());
        borrowRecordMapper.updateById(record);

        log.info("Renew application submitted, recordId={}, userId={}", recordId, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminRenew(Long recordId, Integer extendDays) {
        BorrowRecord record = requireBorrowRecord(recordId);
        ensureBorrowing(record);

        int nextRenewCount = normalizeRenewCount(record) + 1;
        if (nextRenewCount > maxRenewTimes) {
            throw new BusinessException(400, "Maximum renew count reached");
        }

        record.setReturnDate(resolveBaseReturnDate(record).plusDays(resolveRenewDays(extendDays)));
        record.setRenewCount(nextRenewCount);
        record.setUpdateTime(LocalDateTime.now());
        borrowRecordMapper.updateById(record);

        log.info("Borrow renewed by admin, recordId={}, renewCount={}", recordId, nextRenewCount);
    }

    @Override
    public List<BorrowRecord> listPendingRenewApplies() {
        return borrowRecordMapper.selectPendingRenewApplies();
    }

    @Override
    public List<BorrowRecord> listUserRecords(Long userId) {
        requireUser(userId);
        return borrowRecordMapper.selectByUserId(userId);
    }

    @Override
    public Map<String, Object> listPendingApplies(String type, Integer page, Integer size) {
        int resolvedPage = page == null || page < 1 ? 1 : page;
        int resolvedSize = size == null || size < 1 ? 20 : Math.min(size, 100);
        String normalizedType = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);

        List<BorrowRecord> borrowApplies = "RENEW".equals(normalizedType)
                ? List.of()
                : paginate(listPendingBorrowApplies(), resolvedPage, resolvedSize);
        List<BorrowRecord> renewApplies = "BORROW".equals(normalizedType)
                ? List.of()
                : paginate(listPendingRenewApplies(), resolvedPage, resolvedSize);

        Map<String, Object> result = new HashMap<>();
        result.put("borrowApplies", borrowApplies);
        result.put("renewApplies", renewApplies);
        result.put("page", resolvedPage);
        result.put("size", resolvedSize);
        result.put("type", normalizedType);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminApproveRenew(Long recordId) {
        BorrowRecord record = requireBorrowRecord(recordId);
        if (!isRenewApplyPending(record)) {
            throw new BusinessException(400, "Renew application is not pending");
        }
        ensureBorrowing(record);

        int nextRenewCount = normalizeRenewCount(record) + 1;
        if (nextRenewCount > maxRenewTimes) {
            throw new BusinessException(400, "Maximum renew count reached");
        }

        LocalDate returnDate = resolveBaseReturnDate(record).plusDays(resolveRenewDays(record.getRenewApplyDays()));
        borrowRecordMapper.updateRenewApproval(recordId, returnDate, nextRenewCount, LocalDateTime.now());

        log.info("Renew application approved, recordId={}, renewCount={}", recordId, nextRenewCount);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminRejectRenew(Long recordId) {
        BorrowRecord record = requireBorrowRecord(recordId);
        if (!isRenewApplyPending(record)) {
            throw new BusinessException(400, "Renew application is not pending");
        }

        borrowRecordMapper.updateRenewRejection(recordId, LocalDateTime.now());
        log.info("Renew application rejected, recordId={}", recordId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void userRequestReturn(Long userId, Long recordId) {
        requireUser(userId);
        BorrowRecord record = requireBorrowRecord(recordId);
        if (!userId.equals(record.getUserId())) {
            throw new BusinessException(403, "You can only return your own borrow record");
        }
        ensureBorrowing(record);

        record.setUpdateTime(LocalDateTime.now());
        borrowRecordMapper.updateById(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminConfirmReturn(Long recordId) {
        adminConfirmReturnWithDamage(recordId, false, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminConfirmReturnWithDamage(Long recordId, Boolean damage, String damageDescription, BigDecimal damageFine) {
        BorrowRecord record = requireBorrowRecord(recordId);
        ensureBorrowing(record);

        LocalDate today = LocalDate.now();
        BigDecimal totalFine = calculateOverdueFine(record, today, BigDecimal.ONE);
        if (Boolean.TRUE.equals(damage)) {
            totalFine = totalFine.add(normalizeMoney(damageFine));
        }

        if (totalFine.compareTo(BigDecimal.ZERO) > 0) {
            upsertFine(record, totalFine, Boolean.TRUE.equals(damage) ? FINE_REASON_OVERDUE_AND_DAMAGE : FINE_REASON_OVERDUE);
            record.setFineAmount(totalFine);
        } else {
            record.setFineAmount(BigDecimal.ZERO);
        }

        record.setActualReturnDate(today);
        record.setStatus(STATUS_RETURNED);
        record.setUpdateTime(LocalDateTime.now());
        borrowRecordMapper.updateById(record);
        InventoryCopyChangeResponse returnResult = confirmReturnCopy(
                record.getBookId(),
                record.getCopyId(),
                Boolean.TRUE.equals(damage),
                Boolean.TRUE.equals(damage) ? "BORROW_DAMAGE_RETURN" : "BORROW_RETURN",
                currentActor()
        );
        if (returnResult != null && "AVAILABLE".equals(returnResult.getCurrentStatus())) {
            safelyPromotePendingReservations(record.getBookId(), "borrow-return");
        }

        log.info("Borrow return confirmed, recordId={}, totalFine={}, damage={}, note={}",
                recordId, totalFine, damage, damageDescription);
    }

    @Override
    public Map<String, Object> computeFinePreview(Long recordId, BigDecimal ratePerDay) {
        BorrowRecord record = requireBorrowRecord(recordId);
        BigDecimal rate = normalizeRate(ratePerDay);
        LocalDate effectiveDate = resolveFineEffectiveDate(record);
        BigDecimal fineAmount = calculateOverdueFine(record, effectiveDate, rate);

        Map<String, Object> result = new HashMap<>();
        result.put("borrowDate", record.getBorrowDate());
        result.put("returnDate", record.getReturnDate());
        result.put("currentDate", effectiveDate);
        result.put("overdueDays", calculateOverdueDays(record, effectiveDate));
        result.put("fineAmount", fineAmount);
        result.put("hasFineRecord", record.getFineAmount() != null && record.getFineAmount().compareTo(BigDecimal.ZERO) > 0);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminComputeFine(Long recordId, BigDecimal ratePerDay) {
        BorrowRecord record = requireBorrowRecord(recordId);
        BigDecimal fineAmount = calculateOverdueFine(record, resolveFineEffectiveDate(record), normalizeRate(ratePerDay));
        if (fineAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(400, "Borrow record is not overdue");
        }

        upsertFine(record, fineAmount, FINE_REASON_OVERDUE);
        record.setFineAmount(fineAmount);
        record.setUpdateTime(LocalDateTime.now());
        borrowRecordMapper.updateById(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int adminComputeOverdueFines(BigDecimal ratePerDay) {
        BigDecimal rate = normalizeRate(ratePerDay);
        List<BorrowRecord> overdueRecords = borrowRecordMapper.selectOverdueRecords(LocalDate.now());
        int processed = 0;
        for (BorrowRecord record : overdueRecords) {
            BigDecimal fineAmount = calculateOverdueFine(record, LocalDate.now(), rate);
            if (fineAmount.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            upsertFine(record, fineAmount, FINE_REASON_OVERDUE);
            record.setFineAmount(fineAmount);
            record.setUpdateTime(LocalDateTime.now());
            borrowRecordMapper.updateById(record);
            processed++;
        }
        return processed;
    }

    @Override
    public List<BorrowRecord> listUserFines(Long userId) {
        requireUser(userId);
        return borrowRecordMapper.selectUserFineRecords(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BookReservation reserveBook(Long userId, Long bookId) {
        requireUser(userId);
        requireActiveUser(userId, true);
        requireBorrowAllowed(userId, bookId);
        requireBook(bookId);

        boolean alreadyReserved = reservationMapper.selectActiveByBookId(bookId).stream()
                .anyMatch(item -> userId.equals(item.getUserId()));
        if (alreadyReserved) {
            throw new BusinessException(400, "Book already reserved");
        }

        BookReservation reservation = new BookReservation();
        reservation.setUserId(userId);
        reservation.setBookId(bookId);
        reservation.setStatus(RESERVATION_STATUS_PENDING);
        reservation.setReservationDate(LocalDateTime.now());
        reservationMapper.insert(reservation);
        safelyPromotePendingReservations(bookId, "reservation-create");
        return requireReservation(reservation.getBookReservationId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelReservation(Long reservationId, Long userId) {
        requireUser(userId);
        BookReservation reservation = reservationMapper.selectById(reservationId);
        if (reservation == null) {
            throw new BusinessException(404, "Reservation not found");
        }
        if (!userId.equals(reservation.getUserId())) {
            throw new BusinessException(403, "You can only cancel your own reservation");
        }
        if (!isActiveReservation(reservation.getStatus())) {
            throw new BusinessException(400, "Reservation cannot be cancelled");
        }

        LocalDateTime now = LocalDateTime.now();
        int cancelled = reservationMapper.markCancelled(reservationId, now);
        if (cancelled <= 0) {
            throw new BusinessException(409, "Reservation state changed, please retry");
        }

        if (hasReservedInventory(reservation)) {
            InventoryCopyChangeResponse released = releaseReservedCopy(
                    reservation.getBookId(),
                    reservation.getCopyId(),
                    "RESERVATION_CANCEL_RELEASE",
                    userActor(userId)
            );
            if (released != null && "AVAILABLE".equals(released.getCurrentStatus())) {
                safelyPromotePendingReservations(reservation.getBookId(), "reservation-cancel");
            }
        } else if (isReadyReservation(reservation.getStatus())) {
            safelyPromotePendingReservations(reservation.getBookId(), "reservation-cancel-legacy-ready");
        }
    }

    @Override
    public List<BookReservation> getMyReservations(Long userId) {
        requireUser(userId);
        return reservationMapper.selectByUserId(userId);
    }

    @Override
    public List<ReservationQueueSummaryDTO> getActiveReservationSummaries(List<Long> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return List.of();
        }

        List<Long> normalizedBookIds = bookIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (normalizedBookIds.isEmpty()) {
            return List.of();
        }
        return reservationMapper.selectActiveReservationSummaries(normalizedBookIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int expireReadyReservations() {
        LocalDateTime now = LocalDateTime.now();
        List<BookReservation> expiredReservations = reservationMapper.selectReadyToExpire(now);
        int expiredCount = 0;
        Set<Long> affectedBookIds = new LinkedHashSet<>();

        for (BookReservation reservation : expiredReservations) {
            int expired = reservationMapper.markExpired(reservation.getBookReservationId());
            if (expired <= 0) {
                continue;
            }

            expiredCount++;
            affectedBookIds.add(reservation.getBookId());
            if (hasReservedInventory(reservation)) {
                InventoryCopyChangeResponse released = releaseReservedCopy(
                        reservation.getBookId(),
                        reservation.getCopyId(),
                        "RESERVATION_EXPIRE_RELEASE",
                        systemActor()
                );
                if (released != null && "AVAILABLE".equals(released.getCurrentStatus())) {
                    affectedBookIds.add(reservation.getBookId());
                }
            }
        }

        for (Long bookId : affectedBookIds) {
            safelyPromotePendingReservations(bookId, "reservation-expire");
        }
        return expiredCount;
    }

    @Override
    public int reconcilePendingReservations() {
        int promoted = 0;
        for (Long bookId : reservationMapper.selectBookIdsWithPendingReservations()) {
            promoted += promotePendingReservations(bookId, "reservation-reconcile");
        }
        return promoted;
    }

    @Override
    public List<Fine> getMyFineRecords(Long userId) {
        requireUser(userId);
        return fineMapper.selectByUserId(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payFine(Long fineId, Long userId) {
        requireUser(userId);
        Fine fine = fineMapper.selectById(fineId);
        if (fine == null) {
            throw new BusinessException(404, "Fine not found");
        }
        if (!userId.equals(fine.getUserId())) {
            throw new BusinessException(403, "You can only pay your own fine");
        }
        if (FINE_STATUS_PAID.equals(fine.getStatus())) {
            throw new BusinessException(400, "Fine is already paid");
        }

        fine.setStatus(FINE_STATUS_PAID);
        fine.setPaymentDate(LocalDateTime.now());
        fineMapper.updateById(fine);
    }

    @Override
    public List<Fine> getAllFines() {
        return fineMapper.selectAllFines();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminReduceFine(Long fineId, BigDecimal reduceAmount) {
        Fine fine = fineMapper.selectById(fineId);
        if (fine == null) {
            throw new BusinessException(404, "Fine not found");
        }
        if (FINE_STATUS_PAID.equals(fine.getStatus())) {
            throw new BusinessException(400, "Paid fine cannot be reduced");
        }

        BigDecimal reduced = normalizeMoney(reduceAmount);
        if (reduced.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(400, "Reduce amount must be greater than zero");
        }
        if (fine.getAmount() == null || reduced.compareTo(fine.getAmount()) > 0) {
            throw new BusinessException(400, "Reduce amount exceeds fine amount");
        }

        BigDecimal remaining = fine.getAmount().subtract(reduced).setScale(2, RoundingMode.HALF_UP);
        fine.setAmount(remaining);
        if (remaining.compareTo(BigDecimal.ZERO) == 0) {
            fine.setStatus(FINE_STATUS_PAID);
            fine.setPaymentDate(LocalDateTime.now());
        }
        fineMapper.updateById(fine);
    }

    @Override
    public Map<String, Object> adminFineStats() {
        List<Fine> fines = fineMapper.selectAllFines();
        int paidCount = 0;
        int unpaidCount = 0;
        BigDecimal paidAmount = BigDecimal.ZERO;
        BigDecimal unpaidAmount = BigDecimal.ZERO;

        for (Fine fine : fines) {
            if (FINE_STATUS_PAID.equals(fine.getStatus())) {
                paidCount++;
                paidAmount = paidAmount.add(safeAmount(fine.getAmount()));
            } else {
                unpaidCount++;
                unpaidAmount = unpaidAmount.add(safeAmount(fine.getAmount()));
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("totalCount", fines.size());
        result.put("paidCount", paidCount);
        result.put("unpaidCount", unpaidCount);
        result.put("paidAmount", paidAmount.setScale(2, RoundingMode.HALF_UP));
        result.put("unpaidAmount", unpaidAmount.setScale(2, RoundingMode.HALF_UP));
        return result;
    }

    @Override
    public boolean hasUnpaidFines(Long userId) {
        if (userId == null) {
            return false;
        }
        return !fineMapper.selectList(Wrappers.<Fine>lambdaQuery()
                .eq(Fine::getUserId, userId)
                .eq(Fine::getStatus, FINE_STATUS_UNPAID)).isEmpty();
    }

    private void requireBorrowAllowed(Long userId, Long bookId) {
        if (hasUnpaidFines(userId)) {
            throw new BusinessException(400, "User has unpaid fines");
        }
        Integer duplicateCount = borrowRecordMapper.countActiveBorrowByUserAndBook(userId, bookId);
        if (duplicateCount != null && duplicateCount > 0) {
            throw new BusinessException(400, "User already has an active borrow workflow for this book");
        }
        if (borrowRecordMapper.selectOutstandingByUserId(userId).size() >= maxBorrowCount) {
            throw new BusinessException(400, "Maximum borrow limit reached");
        }
    }

    private void ensureBorrowing(BorrowRecord record) {
        if (record.getActualReturnDate() != null
                || record.getStatus() == null
                || record.getStatus() != STATUS_BORROWING
                || record.getApplyStatus() == null
                || record.getApplyStatus() != APPLY_APPROVED) {
            throw new BusinessException(400, "Borrow record is not in borrowing status");
        }
    }

    private void ensureRenewable(BorrowRecord record) {
        ensureBorrowing(record);
        if (record.getRenewApplyStatus() != null && record.getRenewApplyStatus() == APPLY_PENDING) {
            throw new BusinessException(400, "Renew application is already pending");
        }
        if (normalizeRenewCount(record) >= maxRenewTimes) {
            throw new BusinessException(400, "Maximum renew count reached");
        }
        if (record.getReturnDate() != null && LocalDate.now().isAfter(record.getReturnDate())) {
            throw new BusinessException(400, "Overdue book cannot be renewed");
        }
    }

    private BorrowRecord requireBorrowRecord(Long recordId) {
        BorrowRecord record = borrowRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(404, "Borrow record not found");
        }
        return record;
    }

    private BorrowEligibilityUserDTO requireActiveUser(Long userId, boolean requireEmailVerified) {
        BorrowEligibilityUserDTO user = requireBorrowEligibilityUser(userId);
        if (user.getStatus() == null || user.getStatus() != USER_STATUS_ACTIVE) {
            throw new BusinessException(403, "User is not allowed to borrow");
        }
        if (requireEmailVerified && user.getEmailVerified() != null && user.getEmailVerified() != 1) {
            throw new BusinessException(400, "Email verification is required before borrowing");
        }
        return user;
    }

    private Book requireBook(Long bookId) {
        Book book = bookMapper.selectById(bookId);
        if (book == null || (book.getDeleted() != null && book.getDeleted() == 1)) {
            throw new BusinessException(404, "Book not found");
        }
        return book;
    }

    private BorrowEligibilityUserDTO requireBorrowEligibilityUser(Long userId) {
        Result<BorrowEligibilityUserDTO> result = userFeignClient.getBorrowEligibilityUser(userId);
        if (result == null) {
            throw new BusinessException(502, "Failed to fetch user borrow profile");
        }
        if (!result.isSuccess()) {
            throw new BusinessException(result.getCode() == null ? 502 : result.getCode(),
                    result.getMsg() == null ? "Failed to fetch user borrow profile" : result.getMsg());
        }
        BorrowEligibilityUserDTO user = result.getData();
        if (user == null || user.getUserId() == null) {
            throw new BusinessException(404, "User not found");
        }
        return user;
    }

    private void upsertFine(BorrowRecord record, BigDecimal amount, String reason) {
        Fine existing = fineMapper.selectOne(Wrappers.<Fine>lambdaQuery()
                .eq(Fine::getBorrowRecordId, record.getBorrowRecordId())
                .eq(Fine::getStatus, FINE_STATUS_UNPAID)
                .last("LIMIT 1"));

        if (existing == null) {
            Fine fine = new Fine();
            fine.setUserId(record.getUserId());
            fine.setBorrowRecordId(record.getBorrowRecordId());
            fine.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
            fine.setReason(reason);
            fine.setStatus(FINE_STATUS_UNPAID);
            fine.setCreationDate(LocalDateTime.now());
            fineMapper.insert(fine);
            return;
        }

        existing.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        existing.setReason(reason);
        fineMapper.updateById(existing);
    }

    private int resolveBorrowDays(Integer days) {
        int resolved = (days == null || days <= 0) ? Math.min(maxBorrowDays, DEFAULT_BORROW_DAYS) : days;
        if (resolved < MIN_BORROW_DAYS || resolved > MAX_BORROW_DAYS) {
            throw new BusinessException(400, "Borrow days must be between 1 and 180");
        }
        return resolved;
    }

    private int resolveRenewDays(Integer days) {
        int resolved = (days == null || days <= 0) ? DEFAULT_RENEW_DAYS : days;
        if (resolved < MIN_RENEW_DAYS || resolved > MAX_RENEW_DAYS) {
            throw new BusinessException(400, "Renew days must be between 1 and 60");
        }
        return resolved;
    }

    private BigDecimal normalizeRate(BigDecimal ratePerDay) {
        if (ratePerDay == null || ratePerDay.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP);
        }
        return ratePerDay.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal normalizeMoney(BigDecimal amount) {
        if (amount == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (amount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(400, "Amount must not be negative");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateOverdueFine(BorrowRecord record, LocalDate effectiveDate, BigDecimal ratePerDay) {
        long overdueDays = calculateOverdueDays(record, effectiveDate);
        if (overdueDays <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return ratePerDay.multiply(BigDecimal.valueOf(overdueDays)).setScale(2, RoundingMode.HALF_UP);
    }

    private long calculateOverdueDays(BorrowRecord record, LocalDate effectiveDate) {
        if (record.getReturnDate() == null || effectiveDate == null || !effectiveDate.isAfter(record.getReturnDate())) {
            return 0L;
        }
        return ChronoUnit.DAYS.between(record.getReturnDate(), effectiveDate);
    }

    private LocalDate resolveFineEffectiveDate(BorrowRecord record) {
        return record.getActualReturnDate() == null ? LocalDate.now() : record.getActualReturnDate();
    }

    private LocalDate resolveBaseReturnDate(BorrowRecord record) {
        return record.getReturnDate() == null ? LocalDate.now() : record.getReturnDate();
    }

    private int normalizeRenewCount(BorrowRecord record) {
        return record.getRenewCount() == null ? 0 : record.getRenewCount();
    }

    private boolean isBorrowApplyPending(BorrowRecord record) {
        return record.getApplyStatus() != null && record.getApplyStatus() == APPLY_PENDING;
    }

    private boolean isRenewApplyPending(BorrowRecord record) {
        return record.getRenewApplyStatus() != null && record.getRenewApplyStatus() == APPLY_PENDING;
    }

    private boolean isActiveReservation(String status) {
        return RESERVATION_STATUS_PENDING.equals(status)
                || LEGACY_RESERVATION_STATUS_NOTIFIED.equals(status)
                || RESERVATION_STATUS_READY.equals(status);
    }

    private boolean isReadyReservation(String status) {
        return RESERVATION_STATUS_READY.equals(status) || LEGACY_RESERVATION_STATUS_NOTIFIED.equals(status);
    }

    private boolean hasReservedInventory(BookReservation reservation) {
        return reservation != null && reservation.getCopyId() != null;
    }

    private BookReservation requireReservation(Long reservationId) {
        BookReservation reservation = reservationMapper.selectById(reservationId);
        if (reservation == null) {
            throw new BusinessException(404, "Reservation not found");
        }
        return reservation;
    }

    private void completeReservation(BookReservation reservation, LocalDateTime completeDate) {
        if (reservation == null) {
            return;
        }
        int updated = reservationMapper.markCompleted(
                reservation.getBookReservationId(),
                completeDate == null ? LocalDateTime.now() : completeDate
        );
        if (updated <= 0) {
            throw new BusinessException(409, "Reservation state changed, please retry");
        }
    }

    private int promotePendingReservations(Long bookId, String trigger) {
        int promoted = 0;
        while (true) {
            BookReservation nextPending = reservationMapper.selectFirstPendingByBookId(bookId);
            if (nextPending == null) {
                return promoted;
            }

            InventoryCopyChangeResponse reservedCopy;
            try {
                reservedCopy = reservePendingBorrowCopy(
                        bookId,
                        "RESERVATION_READY_" + normalizeReservationTrigger(trigger),
                        systemActor()
                );
            } catch (BusinessException ex) {
                if (isNoAvailableCopyConflict(ex)) {
                    return promoted;
                }
                throw ex;
            }

            LocalDateTime readyDate = LocalDateTime.now();
            int updated = reservationMapper.promoteToReady(
                    nextPending.getBookReservationId(),
                    reservedCopy.getCopyId(),
                    readyDate,
                    readyDate.plusDays(resolveReservationDays())
            );
            if (updated <= 0) {
                compensateReserveRollback(
                        bookId,
                        reservedCopy.getCopyId(),
                        "RESERVATION_READY_COMPENSATE_RELEASE",
                        systemActor(),
                        reservedCopy.getOperationId()
                );
                continue;
            }

            promoted++;
            log.info("Reservation promoted to ready, reservationId={}, bookId={}, copyId={}, trigger={}",
                    nextPending.getBookReservationId(), bookId, reservedCopy.getCopyId(), trigger);
        }
    }

    private void safelyPromotePendingReservations(Long bookId, String trigger) {
        try {
            int promoted = promotePendingReservations(bookId, trigger);
            if (promoted > 0) {
                log.info("Reservation queue advanced, bookId={}, promotedCount={}, trigger={}", bookId, promoted, trigger);
            }
        } catch (Exception ex) {
            log.error("Failed to advance reservation queue, bookId={}, trigger={}", bookId, trigger, ex);
        }
    }

    private boolean isNoAvailableCopyConflict(BusinessException ex) {
        return ex != null && ex.getCode() != null && ex.getCode() == 409;
    }

    private int resolveReservationDays() {
        return reservationDays <= 0 ? 3 : reservationDays;
    }

    private String normalizeReservationTrigger(String trigger) {
        if (trigger == null || trigger.isBlank()) {
            return "SYSTEM";
        }
        return trigger.trim().toUpperCase(Locale.ROOT).replace('-', '_');
    }

    private <T> List<T> paginate(List<T> source, int page, int size) {
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        int fromIndex = Math.max((page - 1) * size, 0);
        if (fromIndex >= source.size()) {
            return List.of();
        }
        int toIndex = Math.min(fromIndex + size, source.size());
        return source.subList(fromIndex, toIndex);
    }

    private BigDecimal safeAmount(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO : amount;
    }

    private InventoryCopyChangeResponse reservePendingBorrowCopy(Long bookId, String reason, InventoryCommandActor actor) {
        InventoryCommandContext command = newInventoryCommandContext("reserve", actor);
        return unwrapBookInventoryResult(bookFeignClient.reservePendingBorrow(InventoryCopyRequest.builder()
                .operationId(command.operationId())
                .referenceOperationId(command.referenceOperationId())
                .sourceService(INVENTORY_SOURCE_SERVICE)
                .initiatorType(command.initiatorType())
                .initiatorId(command.initiatorId())
                .occurredAt(command.occurredAt())
                .bookId(bookId)
                .reason(reason)
                .build()), "Failed to reserve available copy");
    }

    private InventoryCopyChangeResponse checkoutBorrowCopy(Long bookId, Long copyId, boolean preferReserved, String reason, InventoryCommandActor actor) {
        InventoryCommandContext command = newInventoryCommandContext("checkout", actor);
        return unwrapBookInventoryResult(bookFeignClient.checkoutCopy(InventoryCheckoutRequest.builder()
                .operationId(command.operationId())
                .referenceOperationId(command.referenceOperationId())
                .sourceService(INVENTORY_SOURCE_SERVICE)
                .initiatorType(command.initiatorType())
                .initiatorId(command.initiatorId())
                .occurredAt(command.occurredAt())
                .bookId(bookId)
                .copyId(copyId)
                .preferReserved(preferReserved)
                .reason(reason)
                .build()), "Failed to checkout borrow copy");
    }

    private InventoryCopyChangeResponse releaseReservedCopy(Long bookId, Long copyId, String reason, InventoryCommandActor actor) {
        InventoryCommandContext command = newInventoryCommandContext("release", actor);
        return unwrapBookInventoryResult(bookFeignClient.releaseReservedCopy(InventoryCopyRequest.builder()
                .operationId(command.operationId())
                .referenceOperationId(command.referenceOperationId())
                .sourceService(INVENTORY_SOURCE_SERVICE)
                .initiatorType(command.initiatorType())
                .initiatorId(command.initiatorId())
                .occurredAt(command.occurredAt())
                .bookId(bookId)
                .copyId(copyId)
                .reason(reason)
                .build()), "Failed to release reserved copy");
    }

    private InventoryCopyChangeResponse confirmReturnCopy(Long bookId, Long copyId, boolean damaged, String reason, InventoryCommandActor actor) {
        InventoryCommandContext command = newInventoryCommandContext("return", actor);
        return unwrapBookInventoryResult(bookFeignClient.confirmReturn(InventoryReturnRequest.builder()
                .operationId(command.operationId())
                .referenceOperationId(command.referenceOperationId())
                .sourceService(INVENTORY_SOURCE_SERVICE)
                .initiatorType(command.initiatorType())
                .initiatorId(command.initiatorId())
                .occurredAt(command.occurredAt())
                .bookId(bookId)
                .copyId(copyId)
                .damaged(damaged)
                .reason(reason)
                .build()), "Failed to confirm returned copy");
    }

    private void compensateReserveRollback(Long bookId, Long copyId, String reason, InventoryCommandActor actor,
                                           String referenceOperationId) {
        InventoryCommandContext command = newCompensationCommandContext(actor, referenceOperationId, "release");
        try {
            unwrapBookInventoryResult(bookFeignClient.releaseReservedCopy(InventoryCopyRequest.builder()
                    .operationId(command.operationId())
                    .referenceOperationId(command.referenceOperationId())
                    .sourceService(INVENTORY_SOURCE_SERVICE)
                    .initiatorType(command.initiatorType())
                    .initiatorId(command.initiatorId())
                    .occurredAt(command.occurredAt())
                    .bookId(bookId)
                    .copyId(copyId)
                    .reason(reason)
                    .build()), "Failed to release reserved copy");
            log.warn("Compensated reserved copy release, bookId={}, copyId={}, referenceOperationId={}",
                    bookId, copyId, referenceOperationId);
        } catch (Exception ex) {
            log.error("Failed to compensate reserved copy release, bookId={}, copyId={}, referenceOperationId={}",
                    bookId, copyId, referenceOperationId, ex);
        }
    }

    private void compensateCheckoutRollback(Long bookId, Long copyId, String previousStatus, String reason,
                                            InventoryCommandActor actor, String referenceOperationId) {
        InventoryCommandContext command = newCompensationCommandContext(actor, referenceOperationId, "rollback-checkout");
        try {
            unwrapBookInventoryResult(bookFeignClient.rollbackCheckout(InventoryRollbackRequest.builder()
                    .operationId(command.operationId())
                    .referenceOperationId(command.referenceOperationId())
                    .sourceService(INVENTORY_SOURCE_SERVICE)
                    .initiatorType(command.initiatorType())
                    .initiatorId(command.initiatorId())
                    .occurredAt(command.occurredAt())
                    .bookId(bookId)
                    .copyId(copyId)
                    .previousStatus(previousStatus)
                    .reason(reason)
                    .build()), "Failed to rollback checkout copy");
            log.warn("Compensated checkout rollback, bookId={}, copyId={}, previousStatus={}, referenceOperationId={}",
                    bookId, copyId, previousStatus, referenceOperationId);
        } catch (Exception ex) {
            log.error("Failed to compensate checkout copy, bookId={}, copyId={}, previousStatus={}, referenceOperationId={}",
                    bookId, copyId, previousStatus, referenceOperationId, ex);
        }
    }

    private InventoryCopyChangeResponse unwrapBookInventoryResult(Result<InventoryCopyChangeResponse> result, String fallbackMessage) {
        if (result == null) {
            throw new BusinessException(502, fallbackMessage);
        }
        if (!result.isSuccess()) {
            throw new BusinessException(result.getCode() == null ? 502 : result.getCode(),
                    result.getMsg() == null || result.getMsg().isBlank() ? fallbackMessage : result.getMsg());
        }
        if (result.getData() == null) {
            throw new BusinessException(502, fallbackMessage);
        }
        return result.getData();
    }

    private void requireUser(Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "Login required");
        }
    }

    private InventoryCommandContext newInventoryCommandContext(String action, InventoryCommandActor actor) {
        return newInventoryCommandContext(action, actor, null);
    }

    private InventoryCommandContext newInventoryCommandContext(String action, InventoryCommandActor actor,
                                                               String referenceOperationId) {
        InventoryCommandActor resolvedActor = actor == null ? systemActor() : actor;
        return new InventoryCommandContext(
                nextOperationId(action),
                normalizeText(referenceOperationId),
                resolvedActor.initiatorType(),
                resolvedActor.initiatorId(),
                LocalDateTime.now()
        );
    }

    private String nextOperationId(String action) {
        String prefix = action == null || action.isBlank()
                ? "inventory"
                : action.trim().toLowerCase(Locale.ROOT);
        return "borrow-" + prefix + "-" + UUID.randomUUID();
    }

    private InventoryCommandActor userActor(Long userId) {
        return new InventoryCommandActor(INITIATOR_TYPE_USER, userId == null ? SYSTEM_INITIATOR_ID : userId);
    }

    private InventoryCommandActor currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return systemActor();
        }

        Long initiatorId = extractPrincipalId(authentication.getPrincipal());
        String initiatorType = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals)
                ? INITIATOR_TYPE_ADMIN
                : INITIATOR_TYPE_USER;

        return new InventoryCommandActor(
                initiatorType,
                initiatorId == null ? SYSTEM_INITIATOR_ID : initiatorId
        );
    }

    private InventoryCommandActor systemActor() {
        return new InventoryCommandActor(INITIATOR_TYPE_SYSTEM, SYSTEM_INITIATOR_ID);
    }

    private InventoryCommandContext newCompensationCommandContext(InventoryCommandActor actor, String referenceOperationId,
                                                                  String action) {
        return newInventoryCommandContext("compensate-" + action, actor, referenceOperationId);
    }

    private Long extractPrincipalId(Object principal) {
        if (principal instanceof Long value) {
            return value;
        }
        if (principal instanceof Number value) {
            return value.longValue();
        }
        if (principal instanceof String value) {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record InventoryCommandActor(String initiatorType, Long initiatorId) {
    }

    private record InventoryCommandContext(String operationId, String referenceOperationId,
                                           String initiatorType, Long initiatorId,
                                           LocalDateTime occurredAt) {
    }
}
