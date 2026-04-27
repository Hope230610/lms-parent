package com.lms.book.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.book.entity.Book;
import com.lms.book.feign.BorrowReservationFeignClient;
import com.lms.book.mapper.BookCollectionMapper;
import com.lms.book.mapper.BookCopyMapper;
import com.lms.book.mapper.BookMapper;
import com.lms.book.mapper.CategoryMapper;
import com.lms.book.service.impl.BookServiceImpl;
import com.lms.common.dto.reservation.ReservationQueueSummaryDTO;
import com.lms.common.result.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class BookServiceReservationSummaryTest {

    private final BookMapper bookMapper = mock(BookMapper.class);
    private final BookCollectionMapper bookCollectionMapper = mock(BookCollectionMapper.class);
    private final BookCopyMapper bookCopyMapper = mock(BookCopyMapper.class);
    private final CategoryMapper categoryMapper = mock(CategoryMapper.class);
    private final BorrowReservationFeignClient borrowReservationFeignClient = mock(BorrowReservationFeignClient.class);
    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);

    private BookServiceImpl bookService;

    @BeforeEach
    void setUp() {
        bookService = new BookServiceImpl(
                bookMapper,
                bookCollectionMapper,
                bookCopyMapper,
                categoryMapper,
                borrowReservationFeignClient,
                redisTemplate,
                new ObjectMapper()
        );
    }

    @Test
    void queryBooks_loadsReservationQueueLengthsInBatch() {
        Book first = book(11L);
        Book second = book(12L);
        given(bookMapper.selectBooks("java")).willReturn(List.of(first, second));
        mockCopyStats(11L, 3, 1, 1);
        mockCopyStats(12L, 2, 2, 0);
        given(borrowReservationFeignClient.getActiveReservationSummaries(anyCollection()))
                .willReturn(Result.success(List.of(
                        ReservationQueueSummaryDTO.builder()
                                .bookId(11L)
                                .activeReservationCount(2)
                                .build()
                )));

        List<Book> result = bookService.queryBooks("java");

        ArgumentCaptor<Collection<Long>> idsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(borrowReservationFeignClient).getActiveReservationSummaries(idsCaptor.capture());
        assertThat(idsCaptor.getValue()).containsExactly(11L, 12L);
        assertThat(result.get(0).getReservationQueueLength()).isEqualTo(2);
        assertThat(result.get(1).getReservationQueueLength()).isZero();
    }

    @Test
    void queryBooks_fallsBackToZeroWhenBorrowReadContractFails() {
        Book book = book(11L);
        given(bookMapper.selectBooks("java")).willReturn(List.of(book));
        mockCopyStats(11L, 1, 1, 0);
        given(borrowReservationFeignClient.getActiveReservationSummaries(anyCollection()))
                .willThrow(new RuntimeException("borrow-service unavailable"));

        List<Book> result = bookService.queryBooks("java");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getReservationQueueLength()).isZero();
    }

    private void mockCopyStats(Long bookId, Integer total, Integer available, Integer borrowed) {
        given(bookCopyMapper.countByBookId(bookId)).willReturn(total);
        given(bookCopyMapper.countByBookIdAndStatus(bookId, "AVAILABLE")).willReturn(available);
        given(bookCopyMapper.countByBookIdAndStatus(bookId, "BORROWED")).willReturn(borrowed);
    }

    private Book book(Long bookId) {
        Book book = new Book();
        book.setBookId(bookId);
        return book;
    }
}
