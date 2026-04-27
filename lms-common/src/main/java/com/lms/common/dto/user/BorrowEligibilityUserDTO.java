package com.lms.common.dto.user;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BorrowEligibilityUserDTO implements Serializable {

    private Long userId;

    private String role;

    private Integer status;

    private Integer emailVerified;
}
