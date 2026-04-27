package com.lms.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Legacy-compatible change password request")
public class ChangePasswordRequest {

    @Schema(description = "Old password")
    private String oldPassword;

    @Schema(description = "New password")
    private String newPassword;
}
