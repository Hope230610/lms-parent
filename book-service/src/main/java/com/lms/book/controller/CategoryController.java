package com.lms.book.controller;

import com.lms.book.entity.Category;
import com.lms.book.service.BookService;
import com.lms.common.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Category controller
 */
@Tag(name = "Categories", description = "Category management APIs")
@RestController
@RequestMapping("/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final BookService bookService;

    @Operation(summary = "Get all categories", description = "Get all categories")
    @GetMapping
    public Result<List<Category>> getAllCategories() {
        List<Category> categories = bookService.getAllCategories();
        return Result.success(categories);
    }

    @GetMapping("/getAllCategories")
    public Result<List<Category>> getAllCategoriesAlias() {
        return getAllCategories();
    }

    @Operation(summary = "Get category by ID", description = "Get category by ID")
    @GetMapping("/{id}")
    public Result<Category> getCategoryById(@PathVariable Long id) {
        Category category = bookService.getCategoryById(id);
        return Result.success(category);
    }

    @PostMapping("/addCategory")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Category> addCategory(@RequestBody Category category) {
        Category result = bookService.addCategory(category);
        return Result.success(result);
    }

    @Operation(summary = "Update category", description = "Update category (admin)")
    @PutMapping("/modifyCategory")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Category> updateCategory(@RequestBody Category category) {
        if (category.getCategoryId() == null) {
            return Result.error("Category ID is required");
        }
        Category result = bookService.updateCategory(category.getCategoryId(), category);
        return Result.success(result);
    }

    @Operation(summary = "Delete category", description = "Delete category (admin)")
    @DeleteMapping("/deleteCategory/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> deleteCategory(@PathVariable Long id) {
        bookService.deleteCategory(id);
        return Result.success();
    }
}
