package com.lms.book.mapper;

import com.lms.book.entity.BookCollection;
import org.apache.ibatis.annotations.Param;

public interface BookCollectionMapper {

    void insert(BookCollection collection);

    void deleteByUserIdAndBookId(@Param("userId") Long userId, @Param("bookId") Long bookId);

    int countByUserIdAndBookId(@Param("userId") Long userId, @Param("bookId") Long bookId);
}
