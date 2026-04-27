package com.lms.borrow.feign;

import com.lms.common.dto.user.BorrowEligibilityUserDTO;
import com.lms.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * User service Feign client
 */
@FeignClient(name = "user-service", url = "${USER_SERVICE_URL:http://localhost:8082}")
public interface UserFeignClient {

    @GetMapping("/internal/users/{userId}/borrow-profile")
    Result<BorrowEligibilityUserDTO> getBorrowEligibilityUser(@PathVariable("userId") Long userId);
}
