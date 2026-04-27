package com.lms.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Update user profile request DTO
 */
@Data
@Schema(description = "Update user profile request")
public class UpdateUserRequest {

    @Schema(description = "Name")
    @Size(max = 100, message = "Name must be less than 100 characters")
    private String name;

    @Schema(description = "Phone")
    @Size(max = 20, message = "Phone must be less than 20 characters")
    private String phone;

    @Schema(description = "Email")
    @Email(message = "Invalid email format")
    private String email;
}
