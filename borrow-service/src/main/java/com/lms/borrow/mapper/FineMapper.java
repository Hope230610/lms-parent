package com.lms.borrow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lms.borrow.entity.Fine;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * Fine mapper
 */
public interface FineMapper extends BaseMapper<Fine> {

    List<Fine> selectByUserId(@Param("userId") Long userId);

    List<Fine> selectAllFines();
}
