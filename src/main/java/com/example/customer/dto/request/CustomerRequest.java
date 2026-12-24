package com.example.customer.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(description = "Fields required to register a customer")
public record CustomerRequest(
        @Schema(description = "Customer's display name", example = "Mahesh", maxLength = 150)
        @NotBlank(message = "Customer name is required")
        @Size(max = 150, message = "Customer name must be at most 150 characters")
        String customerName,

        @Schema(description = "Unique customer email address", example = "mahesh@example.com", maxLength = 255)
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid email address")
        @Size(max = 255, message = "Email must be at most 255 characters")
        String email,

        @Schema(description = "Phone in international format, optionally prefixed with +", example = "9876543210")
        @NotBlank(message = "Phone number is required")
        @Pattern(regexp = "^(?:\\+[1-9]\\d{7,13}|[1-9]\\d{7,14})$",
                message = "Phone number must contain 8 to 15 digits and may start with +")
        String phoneNumber,

        @Schema(description = "UUID of the merchant this customer belongs to",
                example = "550e8400-e29b-41d4-a716-446655440000")
        @NotNull(message = "Merchant ID is required")
        UUID merchantId) {
}
