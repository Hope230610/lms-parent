package com.lms.common.dto.inventory;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryCheckoutRequest implements Serializable {

    private String operationId;

    private String referenceOperationId;

    private String sourceService;

    private String initiatorType;

    private Long initiatorId;

    private LocalDateTime occurredAt;

    private Long bookId;

    private Long copyId;

    private boolean preferReserved;

    private String reason;
}
