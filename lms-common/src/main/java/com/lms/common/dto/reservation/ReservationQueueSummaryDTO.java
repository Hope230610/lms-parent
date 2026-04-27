package com.lms.common.dto.reservation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Minimal reservation queue summary exposed for cross-service reads.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReservationQueueSummaryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long bookId;

    private Integer activeReservationCount;
}
