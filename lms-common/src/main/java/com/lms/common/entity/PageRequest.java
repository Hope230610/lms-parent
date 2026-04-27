package com.lms.common.entity;

import lombok.Data;

import java.io.Serializable;

/**
 * Page request DTO
 */
@Data
public class PageRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Current page number (starting from 1)
     */
    private Integer pageNum = 1;

    /**
     * Page size
     */
    private Integer pageSize = 10;

    /**
     * Sort field
     */
    private String orderBy;

    /**
     * Sort direction: asc/desc
     */
    private String sortOrder = "desc";
}
