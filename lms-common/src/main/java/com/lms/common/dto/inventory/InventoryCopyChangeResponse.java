package com.lms.common.dto.inventory;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryCopyChangeResponse implements Serializable {

    private String operationId;

    private Long bookId;

    private Long copyId;

    private String previousStatus;

    private String currentStatus;

    private Integer stock;
}
