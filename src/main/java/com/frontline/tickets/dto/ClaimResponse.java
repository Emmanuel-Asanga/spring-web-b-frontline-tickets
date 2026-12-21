package com.frontline.tickets.dto;

import com.frontline.tickets.model.ClaimStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "An issued ticket. Event name, ticket type name and price are recorded at the time of claiming "
        + "and do not change if the event or ticket type is later edited or deleted.")
public record ClaimResponse(
        @Schema(example = "1") Long id,
        @Schema(description = "Reference printed on the ticket", example = "FT-7Q2K9XWD") String ticketReference,
        ClaimStatus status,
        @Schema(example = "2") Long eventId,
        @Schema(example = "Tech in Kumasi") String eventName,
        @Schema(example = "3") Long ticketTypeId,
        @Schema(example = "Conference pass") String ticketTypeName,
        @Schema(description = "Price at the time of claiming", example = "300.00") BigDecimal price,
        @Schema(example = "Ama Mensah") String buyerName,
        @Schema(example = "ama@example.com") String buyerEmail,
        Instant claimedAt) {
}
