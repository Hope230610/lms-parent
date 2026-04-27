package com.lms.book.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lms.book.entity.Category;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * Category mapper
 */
public interface CategoryMapper extends BaseMapper<Category> {

    /**
     * Get root categories
     */
    List<Category> selectRootCategories();

    /**
     * Get subcategories
     */
    List<Category> selectSubCategories(@Param("parentId") Long parentId);
}
