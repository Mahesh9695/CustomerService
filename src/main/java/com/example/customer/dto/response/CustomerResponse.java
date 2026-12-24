package com.example.customer.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.UUID;

@Schema(description = "Customer details returned after registration")
public record CustomerResponse(
        @Schema(description = "Server-generated customer identifier")
        UUID customerId,
        @Schema(description = "Customer's display name")
        String customerName,
        @Schema(description = "Customer's email address")
        String email,
        @Schema(description = "Customer's phone number")
        String phoneNumber,
        @Schema(description = "UUID of the merchant this customer belongs to")
        UUID merchantId,
        @Schema(description = "Current customer status", example = "ACTIVE")
        String status,
        @Schema(description = "Customer creation time")
        LocalDateTime createdAt,
        @Schema(description = "Most recent customer update time")
        LocalDateTime updatedAt) {
}
