package com.lms.book.mapper;

import com.lms.book.entity.Book;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BookMapper {

    List<Book> selectByCondition(@Param("keyword") String keyword, @Param("categoryId") Long categoryId);

    List<Book> selectBooks(@Param("keyword") String keyword);

    List<Book> selectAllBooks();

    Book selectBookById(@Param("id") Long id);

    Book selectBookByIsbn(@Param("isbn") String isbn);

    void insertBook(Book book);

    void updateBook(Book book);

    void softDeleteById(@Param("id") Long id);

    List<Book> getCollectedBooks(@Param("userId") Long userId);

    List<Book> selectLowStockBooks(@Param("threshold") int threshold);

    List<Book> selectAvailableBooks();

    int updateStock(@Param("bookId") Long bookId, @Param("delta") Integer delta);
}
