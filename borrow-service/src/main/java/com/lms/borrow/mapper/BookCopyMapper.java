package com.lms.borrow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lms.borrow.entity.BookCopy;
import org.apache.ibatis.annotations.Param;

public interface BookCopyMapper extends BaseMapper<BookCopy> {

    BookCopy selectFirstByBookIdAndStatus(@Param("bookId") Long bookId, @Param("status") String status);

    Integer updateStatusIfMatch(@Param("copyId") Long copyId,
                                @Param("newStatus") String newStatus,
                                @Param("expectedStatus") String expectedStatus);
}
