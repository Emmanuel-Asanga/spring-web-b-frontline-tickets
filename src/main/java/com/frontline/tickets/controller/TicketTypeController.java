package com.frontline.tickets.controller;

import com.frontline.tickets.dto.TicketTypeRequest;
import com.frontline.tickets.dto.TicketTypeResponse;
import com.frontline.tickets.service.TicketTypeService;
import com.frontline.tickets.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@Tag(name = "Ticket types")
@RequestMapping("/api/events/{eventId}/ticket-types")
public class TicketTypeController {

    private static final String JSON = "application/json";

    private final TicketTypeService service;

    public TicketTypeController(TicketTypeService service) { this.service = service; }

    @Operation(summary = "List an event's ticket types")
    @ApiResponse(responseCode = "200", description = "The ticket types, in id order")
    @ApiResponse(responseCode = "400", description = "Non-numeric id: Spring Boot's default error body {timestamp, status, error, path}", content = @Content)
    @ApiResponse(responseCode = "404", description = "Unknown event",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @GetMapping
    public List<TicketTypeResponse> list(@PathVariable Long eventId) { return service.listForEvent(eventId); }

    @Operation(summary = "Fetch one ticket type")
    @ApiResponse(responseCode = "200", description = "The ticket type")
    @ApiResponse(responseCode = "400", description = "Non-numeric id: Spring Boot's default error body {timestamp, status, error, path}", content = @Content)
    @ApiResponse(responseCode = "404", description = "Unknown event, unknown ticket type, or a ticket type of another event",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @GetMapping("/{id}")
    public TicketTypeResponse get(@PathVariable Long eventId, @PathVariable Long id) { return service.get(eventId, id); }

    @Operation(summary = "Add a ticket type (a ticket category such as Standard or VIP)")
    @ApiResponse(responseCode = "201", description = "Ticket type created",
            headers = @Header(name = "Location", description = "URI of the new resource", schema = @Schema(type = "string", format = "uri")))
    @ApiResponse(responseCode = "400", description = "Validation failed: ApiError with the invalid fields in 'fields'. A malformed JSON body or a non-numeric id instead returns Spring Boot's default error body {timestamp, status, error, path}",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Unknown event",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @PostMapping
    public ResponseEntity<TicketTypeResponse> create(@PathVariable Long eventId,
                                                     @Valid @RequestBody TicketTypeRequest request) {
        TicketTypeResponse created = service.create(eventId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Change a ticket type")
    @ApiResponse(responseCode = "200", description = "The updated ticket type")
    @ApiResponse(responseCode = "400", description = "Validation failed: ApiError with the invalid fields in 'fields'. A malformed JSON body or a non-numeric id instead returns Spring Boot's default error body {timestamp, status, error, path}",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Unknown event, unknown ticket type, or a ticket type of another event",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @PutMapping("/{id}")
    public TicketTypeResponse update(@PathVariable Long eventId, @PathVariable Long id,
                                     @Valid @RequestBody TicketTypeRequest request) {
        return service.update(eventId, id, request);
    }

    @Operation(summary = "Remove a ticket type")
    @ApiResponse(responseCode = "204", description = "Ticket type removed")
    @ApiResponse(responseCode = "400", description = "Non-numeric id: Spring Boot's default error body {timestamp, status, error, path}", content = @Content)
    @ApiResponse(responseCode = "404", description = "Unknown event, unknown ticket type, or a ticket type of another event",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long eventId, @PathVariable Long id) {
        service.delete(eventId, id);
        return ResponseEntity.noContent().build();
    }
}
