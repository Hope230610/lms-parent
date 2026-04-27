package com.lms.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "Legacy-compatible modify status request")
public class LegacyModifyStatusRequest {

    @NotBlank(message = "Username is required")
    private String username;

    @NotNull(message = "Status is required")
    private Integer status;
}
