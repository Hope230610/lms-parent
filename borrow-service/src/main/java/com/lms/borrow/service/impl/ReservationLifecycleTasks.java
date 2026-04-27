package com.lms.borrow.service.impl;

import com.lms.borrow.service.BorrowService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationLifecycleTasks {

    private final BorrowService borrowService;

    @Scheduled(fixedDelayString = "${borrow.reservation-reconcile-fixed-delay-ms:300000}")
    public void reconcileReservationLifecycle() {
        int expired = borrowService.expireReadyReservations();
        int promoted = borrowService.reconcilePendingReservations();

        if (expired > 0 || promoted > 0) {
            log.info("Reservation lifecycle reconciled, expiredCount={}, promotedCount={}", expired, promoted);
        }
    }
}
