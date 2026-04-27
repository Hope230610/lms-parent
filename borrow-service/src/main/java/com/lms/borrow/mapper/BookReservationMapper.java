package com.lms.borrow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lms.borrow.entity.BookReservation;
import com.lms.common.dto.reservation.ReservationQueueSummaryDTO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * Book reservation mapper
 */
public interface BookReservationMapper extends BaseMapper<BookReservation> {

    List<BookReservation> selectByUserId(@Param("userId") Long userId);

    List<BookReservation> selectActiveByBookId(@Param("bookId") Long bookId);

    BookReservation selectReadyReservationByUserAndBook(@Param("userId") Long userId,
                                                        @Param("bookId") Long bookId);

    BookReservation selectFirstPendingByBookId(@Param("bookId") Long bookId);

    List<BookReservation> selectReadyToExpire(@Param("now") java.time.LocalDateTime now);

    List<Long> selectBookIdsWithPendingReservations();

    List<ReservationQueueSummaryDTO> selectActiveReservationSummaries(@Param("bookIds") List<Long> bookIds);

    int promoteToReady(@Param("reservationId") Long reservationId,
                       @Param("copyId") Long copyId,
                       @Param("readyDate") java.time.LocalDateTime readyDate,
                       @Param("expiryDate") java.time.LocalDateTime expiryDate);

    int markCompleted(@Param("reservationId") Long reservationId,
                      @Param("completeDate") java.time.LocalDateTime completeDate);

    int markCancelled(@Param("reservationId") Long reservationId,
                      @Param("cancelDate") java.time.LocalDateTime cancelDate);

    int markExpired(@Param("reservationId") Long reservationId);
}
