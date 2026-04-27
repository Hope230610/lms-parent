package com.lms.book.mapper;

import com.lms.book.entity.InventoryLog;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface InventoryLogMapper {

    void insert(InventoryLog log);

    List<InventoryLog> selectByBookId(@Param("bookId") Long bookId);
}
