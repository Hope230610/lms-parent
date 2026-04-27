package com.lms.book.feign;

import com.lms.common.dto.reservation.ReservationQueueSummaryDTO;
import com.lms.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Collection;
import java.util.List;

@FeignClient(name = "borrow-service", url = "${BORROW_SERVICE_URL:http://localhost:8084}")
public interface BorrowReservationFeignClient {

    @GetMapping("/internal/reservations/books/queue-summary")
    Result<List<ReservationQueueSummaryDTO>> getActiveReservationSummaries(@RequestParam("bookIds") Collection<Long> bookIds);
}
