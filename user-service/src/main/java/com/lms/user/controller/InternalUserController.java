package com.lms.user.controller;

import com.lms.common.dto.user.BorrowEligibilityUserDTO;
import com.lms.common.result.Result;
import com.lms.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Internal User APIs", description = "Internal APIs for cross-service user reads")
@RestController
@RequestMapping("/internal/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('INTERNAL')")
public class InternalUserController {

    private final UserService userService;

    @Operation(summary = "Get borrow eligibility profile", description = "Return the minimum user data required by the borrow domain")
    @GetMapping("/{userId}/borrow-profile")
    public Result<BorrowEligibilityUserDTO> getBorrowEligibilityProfile(@PathVariable("userId") Long userId) {
        return Result.success(userService.getBorrowEligibilityUser(userId));
    }
}
