package com.lms.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Login request DTO
 */
@Data
@Schema(description = "Login request")
public class LoginRequest {

    @Schema(description = "Username or email", required = true)
    @NotBlank(message = "Username is required")
    private String username;

    @Schema(description = "Password", required = true)
    @NotBlank(message = "Password is required")
    private String password;
}
