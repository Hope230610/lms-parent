package com.lms.book.mapper;

import com.lms.book.entity.InventoryCommandRecord;
import org.apache.ibatis.annotations.Param;

public interface InventoryCommandRecordMapper {

    void insert(InventoryCommandRecord record);

    InventoryCommandRecord selectByOperationId(@Param("operationId") String operationId);

    int updateCompleted(InventoryCommandRecord record);
}
