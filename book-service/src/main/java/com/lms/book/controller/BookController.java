package com.lms.book.controller;

import com.lms.book.entity.Book;
import com.lms.book.entity.BookCopy;
import com.lms.book.service.BookService;
import com.lms.common.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@Tag(name = "Books", description = "图书管理 APIs")
@RestController
@RequestMapping("/books")
@RequiredArgsConstructor
@Slf4j
public class BookController {

    private final BookService bookService;

    @Operation(summary = "Query books", description = "根据关键词查询图书")
    @GetMapping("/queryBook")
    public Result<List<Book>> queryBook(@RequestParam(required = false) String keyword) {
        return Result.success(bookService.queryBooks(keyword));
    }

    @Operation(summary = "Advanced query books", description = "支持多条件分页查询")
    @GetMapping("/advancedQueryBook")
    public Result<Map<String, Object>> advancedQueryBook(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String status) {
        return Result.success(bookService.advancedQueryBooks(page, size, keyword, categoryId, status));
    }

    @Operation(summary = "Get book detail", description = "根据ID获取图书详情")
    @GetMapping("/detailBook/{id}")
    public Result<Book> detailBook(@PathVariable Long id) {
        return Result.success(bookService.getBookById(id));
    }

    @Operation(summary = "Get book copies", description = "查询指定图书的副本列表")
    @GetMapping("/detailBook/{id}/copies")
    public Result<List<BookCopy>> getBookCopies(@PathVariable("id") Long bookId) {
        return Result.success(bookService.getBookCopies(bookId));
    }

    @Operation(summary = "Add book", description = "添加新图书（管理员）")
    @PostMapping("/addBook")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Book> addBook(@RequestBody Book book, @AuthenticationPrincipal Long adminId) {
        Book result = bookService.addBook(book);
        log.info("Book added by admin: {}, book {}", adminId, result.getBookId());
        return Result.success(result);
    }

    @Operation(summary = "Modify book", description = "更新图书（管理员）")
    @PutMapping("/modifyBooks/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Book> modifyBook(
            @PathVariable Long id,
            @RequestBody Book book,
            @AuthenticationPrincipal Long adminId) {
        Book result = bookService.updateBook(id, book);
        log.info("Book updated by admin: {}, book {}", adminId, id);
        return Result.success(result);
    }

    @Operation(summary = "Delete book", description = "删除图书（管理员）")
    @DeleteMapping("/deleteBook/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> deleteBook(@PathVariable Long id, @AuthenticationPrincipal Long adminId) {
        bookService.deleteBook(id);
        log.info("Book deleted by admin: {}, book {}", adminId, id);
        return Result.success();
    }

    @Operation(summary = "Collect book", description = "收藏一本图书")
    @PostMapping("/collectBooks/{bookId}")
    public Result<Void> collectBook(@PathVariable Long bookId, @AuthenticationPrincipal Long userId) {
        bookService.collectBook(userId, bookId);
        return Result.success();
    }

    @Operation(summary = "Remove collected book", description = "取消收藏一本图书")
    @DeleteMapping("/removeCollect/{bookId}")
    public Result<Void> removeCollect(@PathVariable Long bookId, @AuthenticationPrincipal Long userId) {
        bookService.cancelCollectBook(userId, bookId);
        return Result.success();
    }

    @Operation(summary = "Get my collections", description = "查询当前用户收藏的图书（支持分页）")
    @GetMapping("/collections")
    public Result<Map<String, Object>> getCollections(
            @AuthenticationPrincipal Long userId,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size) {
        return Result.success(bookService.getMyCollection(userId, page, size));
    }

    @Operation(summary = "Batch import books", description = "批量导入图书（管理员）")
    @PostMapping("/batchBook")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> batchBook(@RequestBody List<Book> books) {
        return Result.success(bookService.batchImportBooks(books));
    }

    @Operation(summary = "Import books by CSV", description = "通过 CSV 导入图书（管理员）")
    @PostMapping(value = "/import", consumes = "multipart/form-data")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> importBooks(@RequestParam("file") MultipartFile file) {
        return Result.success(bookService.importBooksFromCsv(file));
    }

    @Operation(summary = "Get available books", description = "获取所有可用图书")
    @GetMapping("/available")
    public Result<List<Book>> getAvailableBooks() {
        return Result.success(bookService.getAvailableBooks());
    }

    @Operation(summary = "Adjust stock", description = "调整图书库存（内部服务）")
    @PutMapping("/internal/{bookId}/stock")
    public Result<Void> adjustStock(@PathVariable Long bookId, @RequestParam Integer delta) {
        bookService.adjustStock(bookId, delta);
        return Result.success();
    }
}
