package com.lms.book.mapper;

import com.lms.book.entity.BookCopy;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BookCopyMapper {

    void batchInsert(@Param("copies") List<BookCopy> copies);

    List<BookCopy> selectByBookId(@Param("bookId") Long bookId);

    BookCopy selectById(@Param("copyId") Long copyId);

    BookCopy selectFirstByBookIdAndStatus(@Param("bookId") Long bookId, @Param("status") String status);

    Integer countByBookId(@Param("bookId") Long bookId);

    Integer countByBookIdAndStatus(@Param("bookId") Long bookId, @Param("status") String status);

    void updateStatus(@Param("copyId") Long copyId, @Param("status") String status);

    Integer updateStatusIfMatch(@Param("copyId") Long copyId,
                                @Param("targetStatus") String targetStatus,
                                @Param("expectedStatus") String expectedStatus);
}
