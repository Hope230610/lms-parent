package com.lms.book.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.lms.book.entity.Book;
import com.lms.book.entity.BookCollection;
import com.lms.book.entity.BookCopy;
import com.lms.book.entity.Category;
import com.lms.book.feign.BorrowReservationFeignClient;
import com.lms.book.mapper.BookCollectionMapper;
import com.lms.book.mapper.BookCopyMapper;
import com.lms.book.mapper.BookMapper;
import com.lms.book.mapper.CategoryMapper;
import com.lms.book.service.BookService;
import com.lms.common.dto.reservation.ReservationQueueSummaryDTO;
import com.lms.common.exception.BusinessException;
import com.lms.common.result.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookServiceImpl implements BookService {

    private static final String CATEGORY_CACHE_KEY = "book:categories:all";

    private final BookMapper bookMapper;
    private final BookCollectionMapper bookCollectionMapper;
    private final BookCopyMapper bookCopyMapper;
    private final CategoryMapper categoryMapper;
    private final BorrowReservationFeignClient borrowReservationFeignClient;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public List<Book> queryBooks(String keyword) {
        List<Book> books = bookMapper.selectBooks(keyword);
        fillBookStats(books);
        return books;
    }

    @Override
    public Book getBookById(Long bookId) {
        Book book = bookMapper.selectBookById(bookId);
        if (book == null) {
            throw new BusinessException(404, "Book not found");
        }
        fillBookStats(List.of(book));
        return book;
    }

    @Override
    @Transactional
    public Book addBook(Book book) {
        validateBookPayload(book, true);
        if (bookMapper.selectBookByIsbn(book.getIsbn()) != null) {
            throw new BusinessException(400, "ISBN already exists");
        }

        LocalDateTime now = LocalDateTime.now();
        int copyCount = normalizeStock(book.getStock());
        book.setStock(copyCount);
        book.setDeleted(0);
        book.setCreateTime(now);
        book.setUpdateTime(now);

        bookMapper.insertBook(book);
        createCopies(book.getBookId(), copyCount, now);

        log.info("Book added: {}, copies {}", book.getBookId(), copyCount);
        return getBookById(book.getBookId());
    }

    @Override
    @Transactional
    public Book updateBook(Long bookId, Book book) {
        Book existingBook = bookMapper.selectBookById(bookId);
        if (existingBook == null) {
            throw new BusinessException(404, "Book not found");
        }

        if (book.getCategoryId() != null && categoryMapper.selectById(book.getCategoryId()) == null) {
            throw new BusinessException(400, "Category not found");
        }

        if (book.getTitle() != null) {
            existingBook.setTitle(book.getTitle());
        }
        if (book.getAuthor() != null) {
            existingBook.setAuthor(book.getAuthor());
        }
        if (book.getCategoryId() != null) {
            existingBook.setCategoryId(book.getCategoryId());
        }
        if (book.getPublisher() != null) {
            existingBook.setPublisher(book.getPublisher());
        }
        if (book.getPublicationDate() != null) {
            existingBook.setPublicationDate(book.getPublicationDate());
        }
        if (book.getDescription() != null) {
            existingBook.setDescription(book.getDescription());
        }
        if (book.getCover() != null) {
            existingBook.setCover(book.getCover());
        }
        existingBook.setUpdateTime(LocalDateTime.now());

        bookMapper.updateBook(existingBook);
        log.info("Book updated: {}", bookId);
        return getBookById(bookId);
    }

    @Override
    @Transactional
    public void deleteBook(Long bookId) {
        Book existingBook = bookMapper.selectBookById(bookId);
        if (existingBook == null) {
            throw new BusinessException(404, "Book not found");
        }

        List<BookCopy> copies = bookCopyMapper.selectByBookId(bookId);
        for (BookCopy copy : copies) {
            if ("BORROWED".equals(copy.getStatus())) {
                throw new BusinessException(400, "Book has borrowed copies and cannot be deleted");
            }
            if ("RESERVED".equals(copy.getStatus())) {
                throw new BusinessException(400, "Book has reserved copies and cannot be deleted");
            }
        }
        for (BookCopy copy : copies) {
            bookCopyMapper.updateStatus(copy.getCopyId(), "SCRAPPED");
        }

        bookMapper.softDeleteById(bookId);
        log.info("Book soft deleted: {}", bookId);
    }

    @Override
    public Map<String, Object> advancedQueryBooks(Integer page, Integer size, String keyword, Long categoryId, String status) {
        int resolvedPage = page == null || page < 1 ? 1 : page;
        int resolvedSize = size == null || size < 1 ? 10 : Math.min(size, 100);

        log.info("advancedQueryBooks called - page={}, size={}, keyword={}, categoryId={}", resolvedPage, resolvedSize, keyword, categoryId);

        try {
            PageHelper.startPage(resolvedPage, resolvedSize);
            List<Book> books = bookMapper.selectByCondition(keyword, categoryId);
            log.info("Books retrieved from DB: {}", books != null ? books.size() : "null");
            fillBookStats(books);
            if (status != null && !status.isBlank()) {
                log.debug("Book status filter {} is not applied in this migration round", status);
            }

            PageInfo<Book> pageInfo = new PageInfo<>(books);
            Map<String, Object> result = new HashMap<>();
            result.put("total", pageInfo.getTotal());
            result.put("records", pageInfo.getList());
            log.info("advancedQueryBooks success - total={}", pageInfo.getTotal());
            return result;
        } catch (Exception ex) {
            log.error("advancedQueryBooks failed", ex);
            throw ex;
        }
    }

    @Override
    @Transactional
    public void collectBook(Long userId, Long bookId) {
        requireUser(userId);
        if (bookMapper.selectBookById(bookId) == null) {
            throw new BusinessException(404, "Book not found");
        }
        if (bookCollectionMapper.countByUserIdAndBookId(userId, bookId) > 0) {
            throw new BusinessException(400, "Book already collected");
        }

        bookCollectionMapper.insert(BookCollection.builder()
                .userId(userId)
                .bookId(bookId)
                .createTime(LocalDateTime.now())
                .build());
    }

    @Override
    @Transactional
    public void cancelCollectBook(Long userId, Long bookId) {
        requireUser(userId);
        bookCollectionMapper.deleteByUserIdAndBookId(userId, bookId);
    }

    @Override
    public Map<String, Object> getMyCollection(Long userId, Integer page, Integer size) {
        requireUser(userId);
        int resolvedPage = page == null || page < 1 ? 1 : page;
        int resolvedSize = size == null || size < 1 ? 10 : Math.min(size, 100);

        PageHelper.startPage(resolvedPage, resolvedSize);
        List<Book> books = bookMapper.getCollectedBooks(userId);
        fillBookStats(books);

        PageInfo<Book> pageInfo = new PageInfo<>(books);
        Map<String, Object> result = new HashMap<>();
        result.put("total", pageInfo.getTotal());
        result.put("records", pageInfo.getList());
        return result;
    }

    @Override
    public List<BookCopy> getBookCopies(Long bookId) {
        if (bookMapper.selectBookById(bookId) == null) {
            throw new BusinessException(404, "Book not found");
        }
        return bookCopyMapper.selectByBookId(bookId);
    }

    @Override
    @Transactional
    public Map<String, Object> batchImportBooks(List<Book> books) {
        Map<String, Object> result = new HashMap<>();
        List<Map<String, String>> failureList = new ArrayList<>();
        if (books == null || books.isEmpty()) {
            result.put("successCount", 0);
            result.put("failureList", failureList);
            return result;
        }

        Set<String> batchIsbns = new HashSet<>();
        int lineNumber = 0;
        for (Book book : books) {
            lineNumber++;
            String isbn = book == null ? null : safeTrim(book.getIsbn());
            if (book == null) {
                failureList.add(failure(lineNumber, "", "Book payload is required"));
                continue;
            }
            if (book.getTitle() == null || book.getTitle().isBlank()) {
                failureList.add(failure(lineNumber, isbn, "Title is required"));
                continue;
            }
            if (book.getAuthor() == null || book.getAuthor().isBlank()) {
                failureList.add(failure(lineNumber, isbn, "Author is required"));
                continue;
            }
            if (isbn == null || isbn.isEmpty()) {
                failureList.add(failure(lineNumber, "", "ISBN is required"));
                continue;
            }
            if (!batchIsbns.add(isbn)) {
                failureList.add(failure(lineNumber, isbn, "Duplicate ISBN in batch"));
                continue;
            }
            if (bookMapper.selectBookByIsbn(isbn) != null) {
                failureList.add(failure(lineNumber, isbn, "ISBN already exists"));
                continue;
            }
            if (book.getCategoryId() != null && categoryMapper.selectById(book.getCategoryId()) == null) {
                failureList.add(failure(lineNumber, isbn, "Category not found"));
            }
        }

        if (!failureList.isEmpty()) {
            result.put("successCount", 0);
            result.put("failureList", failureList);
            return result;
        }

        for (Book book : books) {
            addBook(book);
        }

        result.put("successCount", books.size());
        result.put("failureList", failureList);
        return result;
    }

    @Override
    @Transactional
    public Map<String, Object> importBooksFromCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "CSV file is required");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase().endsWith(".csv")) {
            throw new BusinessException(400, "Only CSV files are supported");
        }

        List<Book> books = new ArrayList<>();
        List<Map<String, String>> parseFailures = new ArrayList<>();
        int lineNumber = 0;

        try (InputStreamReader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
             CSVParser parser = new CSVParser(reader, CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setIgnoreHeaderCase(true)
                     .setTrim(true)
                     .build())) {
            for (CSVRecord record : parser) {
                lineNumber++;
                try {
                    books.add(parseCsvRecord(record));
                } catch (IllegalArgumentException ex) {
                    parseFailures.add(failure(lineNumber, record.isMapped("isbn") ? record.get("isbn") : "", ex.getMessage()));
                }
            }
        } catch (Exception ex) {
            throw new BusinessException(400, "Failed to parse CSV file");
        }

        if (!parseFailures.isEmpty()) {
            Map<String, Object> result = new HashMap<>();
            result.put("successCount", 0);
            result.put("failureList", parseFailures);
            return result;
        }

        return batchImportBooks(books);
    }

    @Override
    public List<Book> getAvailableBooks() {
        List<Book> books = bookMapper.selectAvailableBooks();
        fillBookStats(books);
        return books;
    }

    @Override
    @Transactional
    public void adjustStock(Long bookId, Integer delta) {
        if (delta == null || delta == 0) {
            throw new BusinessException(400, "Stock delta must not be zero");
        }
        if (bookMapper.updateStock(bookId, delta) == 0) {
            throw new BusinessException(409, "Failed to adjust stock");
        }
    }

    @Override
    public List<Category> getAllCategories() {
        String cached = redisTemplate.opsForValue().get(CATEGORY_CACHE_KEY);
        if (cached != null && !cached.isBlank()) {
            try {
                return objectMapper.readValue(cached, new TypeReference<List<Category>>() {});
            } catch (Exception ex) {
                log.warn("Failed to read category cache", ex);
            }
        }

        List<Category> allCategories = categoryMapper.selectList(null);
        List<Category> tree = buildCategoryTree(allCategories);
        try {
            redisTemplate.opsForValue().set(
                    CATEGORY_CACHE_KEY,
                    objectMapper.writeValueAsString(tree),
                    Duration.ofMinutes(30)
            );
        } catch (Exception ex) {
            log.warn("Failed to write category cache", ex);
        }
        return tree;
    }

    private List<Category> buildCategoryTree(List<Category> allCategories) {
        if (allCategories == null || allCategories.isEmpty()) {
            return new ArrayList<>();
        }

        Map<Long, Category> categoryMap = new HashMap<>();
        List<Category> rootCategories = new ArrayList<>();

        for (Category category : allCategories) {
            category.setChildren(new ArrayList<>());
            categoryMap.put(category.getCategoryId(), category);
        }

        for (Category category : allCategories) {
            if (category.getParentId() == null || category.getParentId() == 0) {
                rootCategories.add(category);
            } else {
                Category parent = categoryMap.get(category.getParentId());
                if (parent != null) {
                    parent.getChildren().add(category);
                } else {
                    rootCategories.add(category);
                }
            }
        }

        return rootCategories;
    }

    @Override
    public Category getCategoryById(Long categoryId) {
        Category category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(404, "Category not found");
        }
        return category;
    }

    @Override
    @Transactional
    public Category addCategory(Category category) {
        categoryMapper.insert(category);
        redisTemplate.delete(CATEGORY_CACHE_KEY);
        return category;
    }

    @Override
    @Transactional
    public Category updateCategory(Long categoryId, Category category) {
        Category existingCategory = categoryMapper.selectById(categoryId);
        if (existingCategory == null) {
            throw new BusinessException(404, "Category not found");
        }

        if (category.getCategoryName() != null) {
            existingCategory.setCategoryName(category.getCategoryName());
        }
        if (category.getParentId() != null) {
            existingCategory.setParentId(category.getParentId());
        }

        categoryMapper.updateById(existingCategory);
        redisTemplate.delete(CATEGORY_CACHE_KEY);
        return existingCategory;
    }

    @Override
    @Transactional
    public void deleteCategory(Long categoryId) {
        Category category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(404, "Category not found");
        }
        categoryMapper.deleteById(categoryId);
        redisTemplate.delete(CATEGORY_CACHE_KEY);
    }

    private void validateBookPayload(Book book, boolean requireIsbn) {
        if (book == null) {
            throw new BusinessException(400, "Book payload is required");
        }
        if (book.getTitle() == null || book.getTitle().isBlank()) {
            throw new BusinessException(400, "Title is required");
        }
        if (book.getAuthor() == null || book.getAuthor().isBlank()) {
            throw new BusinessException(400, "Author is required");
        }
        if (requireIsbn && (book.getIsbn() == null || book.getIsbn().isBlank())) {
            throw new BusinessException(400, "ISBN is required");
        }
        if (book.getCategoryId() != null && categoryMapper.selectById(book.getCategoryId()) == null) {
            throw new BusinessException(400, "Category not found");
        }
    }

    private void createCopies(Long bookId, int copyCount, LocalDateTime now) {
        if (copyCount <= 0) {
            return;
        }
        List<BookCopy> copies = new ArrayList<>();
        for (int i = 1; i <= copyCount; i++) {
            copies.add(BookCopy.builder()
                    .bookId(bookId)
                    .location(String.format("A-%03d-%03d", bookId, i))
                    .status("AVAILABLE")
                    .createTime(now)
                    .updateTime(now)
                    .build());
        }
        bookCopyMapper.batchInsert(copies);
    }

    private void fillBookStats(List<Book> books) {
        if (books == null || books.isEmpty()) {
            return;
        }

        Map<Long, Integer> reservationQueueLengths = loadReservationQueueLengths(books);
        books.forEach(book -> fillBookStats(book, reservationQueueLengths));
    }

    private void fillBookStats(Book book, Map<Long, Integer> reservationQueueLengths) {
        if (book == null || book.getBookId() == null) {
            return;
        }
        Integer total = bookCopyMapper.countByBookId(book.getBookId());
        Integer available = bookCopyMapper.countByBookIdAndStatus(book.getBookId(), "AVAILABLE");
        Integer borrowed = bookCopyMapper.countByBookIdAndStatus(book.getBookId(), "BORROWED");
        Integer reservationQueueLength = reservationQueueLengths.getOrDefault(book.getBookId(), 0);

        book.setQuantity(total == null ? 0 : total);
        book.setTotalCopies(total == null ? 0 : total);
        book.setAvailableCopies(available == null ? 0 : available);
        book.setBorrowedCopies(borrowed == null ? 0 : borrowed);
        book.setReservationQueueLength(reservationQueueLength == null ? 0 : reservationQueueLength);
    }

    private Map<Long, Integer> loadReservationQueueLengths(List<Book> books) {
        List<Long> bookIds = books.stream()
                .map(Book::getBookId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (bookIds.isEmpty()) {
            return Map.of();
        }

        try {
            Result<List<ReservationQueueSummaryDTO>> result =
                    borrowReservationFeignClient.getActiveReservationSummaries(bookIds);
            if (result == null || !result.isSuccess() || result.getData() == null) {
                log.warn("Failed to load reservation queue summaries from borrow-service, bookIds={}, resultCode={}",
                        bookIds, result == null ? null : result.getCode());
                return Map.of();
            }

            Map<Long, Integer> reservationQueueLengths = new HashMap<>();
            for (ReservationQueueSummaryDTO summary : result.getData()) {
                if (summary == null || summary.getBookId() == null) {
                    continue;
                }
                reservationQueueLengths.put(summary.getBookId(),
                        summary.getActiveReservationCount() == null ? 0 : summary.getActiveReservationCount());
            }
            return reservationQueueLengths;
        } catch (Exception ex) {
            log.warn("Failed to load reservation queue summaries from borrow-service, bookIds={}", bookIds, ex);
            return Map.of();
        }
    }

    private int normalizeStock(Integer stock) {
        if (stock == null || stock < 0) {
            return 0;
        }
        return stock;
    }

    private void requireUser(Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "Login required");
        }
    }

    private String safeTrim(String value) {
        return value == null ? null : value.trim();
    }

    private Map<String, String> failure(int line, String isbn, String reason) {
        Map<String, String> item = new HashMap<>();
        item.put("line", String.valueOf(line));
        item.put("isbn", isbn == null ? "" : isbn);
        item.put("reason", reason);
        return item;
    }

    private Book parseCsvRecord(CSVRecord record) {
        Book book = new Book();
        book.setTitle(record.isMapped("title") ? safeTrim(record.get("title")) : null);
        book.setAuthor(record.isMapped("author") ? safeTrim(record.get("author")) : null);
        book.setIsbn(record.isMapped("isbn") ? safeTrim(record.get("isbn")) : null);
        book.setPublisher(record.isMapped("publisher") ? safeTrim(record.get("publisher")) : null);
        book.setDescription(record.isMapped("description") ? safeTrim(record.get("description")) : null);
        book.setCover(record.isMapped("cover") ? safeTrim(record.get("cover")) : null);

        if (record.isMapped("category_id")) {
            String rawCategoryId = safeTrim(record.get("category_id"));
            if (rawCategoryId != null && !rawCategoryId.isEmpty()) {
                try {
                    book.setCategoryId(Long.parseLong(rawCategoryId));
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Invalid category_id");
                }
            }
        }
        if (record.isMapped("publication_date")) {
            String rawPublicationDate = safeTrim(record.get("publication_date"));
            if (rawPublicationDate != null && !rawPublicationDate.isEmpty()) {
                try {
                    book.setPublicationDate(LocalDate.parse(rawPublicationDate));
                } catch (Exception ex) {
                    throw new IllegalArgumentException("Invalid publication_date");
                }
            }
        }
        if (record.isMapped("stock")) {
            String rawStock = safeTrim(record.get("stock"));
            if (rawStock != null && !rawStock.isEmpty()) {
                try {
                    book.setStock(Integer.parseInt(rawStock));
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Invalid stock");
                }
            }
        }
        return book;
    }
}
