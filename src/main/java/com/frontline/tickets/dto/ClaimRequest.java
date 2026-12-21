package com.frontline.tickets.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "The buyer claiming one ticket. The event and ticket type come from the URI.")
public record ClaimRequest(
        @Schema(description = "Name of the ticket holder", example = "Ama Mensah", minLength = 1)
        @NotBlank @Size(max = 100) String buyerName,
        @Schema(description = "Email address used to identify and contact the buyer", example = "ama@example.com", minLength = 1)
        @NotBlank @Email @Size(max = 254) String buyerEmail) {
}
