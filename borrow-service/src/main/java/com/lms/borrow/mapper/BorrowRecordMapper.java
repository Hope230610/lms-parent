package com.lms.borrow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lms.borrow.entity.BorrowRecord;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Borrow record mapper
 */
public interface BorrowRecordMapper extends BaseMapper<BorrowRecord> {

    List<BorrowRecord> selectByUserId(@Param("userId") Long userId);

    List<BorrowRecord> selectPendingBorrowApplies();

    List<BorrowRecord> selectPendingRenewApplies();

    List<BorrowRecord> selectOutstandingByUserId(@Param("userId") Long userId);

    Integer countActiveBorrowByUserAndBook(@Param("userId") Long userId, @Param("bookId") Long bookId);

    List<BorrowRecord> selectOverdueRecords(@Param("today") LocalDate today);

    List<BorrowRecord> selectUserFineRecords(@Param("userId") Long userId);

    void updateRenewApproval(@Param("recordId") Long recordId,
                             @Param("returnDate") LocalDate returnDate,
                             @Param("renewCount") Integer renewCount,
                             @Param("updateTime") LocalDateTime updateTime);

    void updateRenewRejection(@Param("recordId") Long recordId,
                              @Param("updateTime") LocalDateTime updateTime);
}
