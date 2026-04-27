package com.lms.book.service;

import com.lms.book.entity.Book;
import com.lms.book.entity.BookCopy;
import com.lms.book.entity.Category;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

public interface BookService {

    List<Book> queryBooks(String keyword);

    Book getBookById(Long bookId);

    Book addBook(Book book);

    Book updateBook(Long bookId, Book book);

    void deleteBook(Long bookId);

    Map<String, Object> advancedQueryBooks(Integer page, Integer size, String keyword, Long categoryId, String status);

    void collectBook(Long userId, Long bookId);

    void cancelCollectBook(Long userId, Long bookId);

    Map<String, Object> getMyCollection(Long userId, Integer page, Integer size);

    List<BookCopy> getBookCopies(Long bookId);

    Map<String, Object> batchImportBooks(List<Book> books);

    Map<String, Object> importBooksFromCsv(MultipartFile file);

    List<Book> getAvailableBooks();

    void adjustStock(Long bookId, Integer delta);

    List<Category> getAllCategories();

    Category getCategoryById(Long categoryId);

    Category addCategory(Category category);

    Category updateCategory(Long categoryId, Category category);

    void deleteCategory(Long categoryId);
}
