package com.lms.user.controller;

import com.lms.common.result.Result;
import com.lms.user.dto.LegacyModifyStatusRequest;
import com.lms.user.dto.UpdateUserRequest;
import com.lms.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "Legacy User Compatibility", description = "Compatibility endpoints for gradual migration")
@RestController
@RequiredArgsConstructor
public class LegacyUserCompatibilityController {

    private final UserService userService;

    @Operation(summary = "Legacy profile update")
    @PostMapping("/updateInform")
    public Result<Void> updateInform(@AuthenticationPrincipal Long userId, @RequestBody UpdateUserRequest request) {
        userService.updateProfile(userId, request);
        return Result.success();
    }

    @Operation(summary = "Legacy admin user list")
    @GetMapping("/account/admin/user-list")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> getLegacyUserList(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword) {
        return Result.success(userService.getUserPage(page, size, status, keyword));
    }

    @Operation(summary = "Legacy admin modify status")
    @PostMapping("/admin/modifyStatus")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> modifyStatus(@Valid @RequestBody LegacyModifyStatusRequest request) {
        userService.updateStatusByUsername(request.getUsername(), request.getStatus());
        return Result.success();
    }

    @Operation(summary = "Legacy admin delete user")
    @DeleteMapping("/admin/deleteUser/{username}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> deleteUser(@org.springframework.web.bind.annotation.PathVariable String username) {
        userService.deleteUserByUsername(username);
        return Result.success();
    }
}
