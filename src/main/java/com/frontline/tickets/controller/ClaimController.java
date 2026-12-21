package com.frontline.tickets.controller;

import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.dto.ClaimResponse;
import com.frontline.tickets.model.IdempotencyKey;
import com.frontline.tickets.service.ClaimOutcome;
import com.frontline.tickets.service.ClaimService;
import com.frontline.tickets.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api")
@Tag(name = "Claims", description = "Claim a ticket safely over an unreliable connection")
public class ClaimController {

    /** Set on a response that repeats the result of an earlier request with the same idempotency key. */
    public static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private static final String JSON = "application/json";

    private final ClaimService service;

    public ClaimController(ClaimService service) { this.service = service; }

    @PostMapping("/events/{eventId}/ticket-types/{ticketTypeId}/claims")
    @Operation(summary = "Claim one ticket of a ticket type",
            description = "Issues one ticket to the buyer. Retry-safe: repeating a request with the same "
                    + "Idempotency-Key and the same details returns the original claim, with the same 201 status, "
                    + "body and Location, plus the header Idempotent-Replayed: true. No second ticket is issued and "
                    + "no stock is used. This holds even if the ticket type has sold out since. Reusing a key with "
                    + "different details is refused with 422. Use a new key for every new purchase. Refused "
                    + "requests (400, 404, 409, 422) are not recorded, so the same key can be sent again.")
    @ApiResponse(responseCode = "201", description = "Ticket issued, or the original claim replayed for a repeated request",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ClaimResponse.class)),
            headers = {
                    @Header(name = "Location", description = "URI of the claim", schema = @Schema(type = "string", format = "uri")),
                    @Header(name = REPLAYED_HEADER, description = "Present with value true only when the claim was replayed",
                            schema = @Schema(type = "string", allowableValues = "true"))
            })
    @ApiResponse(responseCode = "400", description = "Invalid buyer details, missing or invalid Idempotency-Key, "
            + "malformed JSON or a non-numeric id; field-level detail in 'fields'",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Unknown event, unknown ticket type, or a ticket type of another event",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "The ticket type is sold out, or the event has already started "
            + "(sales close at the event's start time, local time at the venue)",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "422", description = "The Idempotency-Key was already used with different request details",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    public ResponseEntity<ClaimResponse> claim(
            @PathVariable Long eventId,
            @PathVariable Long ticketTypeId,
            @Parameter(name = IdempotencyKey.HEADER, in = ParameterIn.HEADER, required = true,
                    description = "Client-generated value, 1-255 characters (a UUID is recommended). Send the same "
                            + "value when retrying the same purchase; send a new value for a new purchase.",
                    schema = @Schema(type = "string", minLength = 1, maxLength = IdempotencyKey.MAX_LENGTH))
            @RequestHeader(name = IdempotencyKey.HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody ClaimRequest request) {
        ClaimOutcome outcome = service.claim(eventId, ticketTypeId, new IdempotencyKey(idempotencyKey), request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/claims/{id}").buildAndExpand(outcome.claim().id()).toUri();
        ResponseEntity.BodyBuilder response = ResponseEntity.created(location);
        if (outcome.replayed()) {
            response.header(REPLAYED_HEADER, "true");
        }
        return response.body(outcome.claim());
    }

    @GetMapping("/claims/{claimId}")
    @Operation(summary = "Read a claim",
            description = "Returns the claim as it was issued. It stays readable after its event or ticket type "
                    + "is edited or deleted.")
    @ApiResponse(responseCode = "200", description = "The claim",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ClaimResponse.class)))
    @ApiResponse(responseCode = "400", description = "Non-numeric claim id",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Unknown claim",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    public ClaimResponse get(@PathVariable Long claimId) { return service.get(claimId); }
}
