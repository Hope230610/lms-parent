package com.lms.book.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Book entity
 */
@Data
@TableName("book")
public class Book implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long bookId;

    private String title;

    private String author;

    private String isbn;

    private Long categoryId;

    private String categoryName;

    private String publisher;

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate publicationDate;

    private Integer stock;

    private String description;

    private Integer quantity;

    private String cover;

    private Integer totalCopies;

    private Integer availableCopies;

    private Integer borrowedCopies;

    private Integer reservationQueueLength;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

    private Integer deleted;
}
