package com.frontline.tickets.controller;

import com.frontline.tickets.dto.EventRequest;
import com.frontline.tickets.dto.EventResponse;
import com.frontline.tickets.service.EventService;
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
@Tag(name = "Events")
@RequestMapping("/api/events")
public class EventController {

    private static final String JSON = "application/json";

    private final EventService service;

    public EventController(EventService service) { this.service = service; }

    @Operation(summary = "List the events")
    @ApiResponse(responseCode = "200", description = "The events, in id order")
    @GetMapping
    public List<EventResponse> list() { return service.list(); }

    @Operation(summary = "Fetch one event")
    @ApiResponse(responseCode = "200", description = "The event")
    @ApiResponse(responseCode = "400", description = "Non-numeric id: Spring Boot's default error body {timestamp, status, error, path}", content = @Content)
    @ApiResponse(responseCode = "404", description = "Unknown event",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @GetMapping("/{id}")
    public EventResponse get(@PathVariable Long id) { return service.get(id); }

    @Operation(summary = "Add an event")
    @ApiResponse(responseCode = "201", description = "Event created",
            headers = @Header(name = "Location", description = "URI of the new resource", schema = @Schema(type = "string", format = "uri")))
    @ApiResponse(responseCode = "400", description = "Validation failed: ApiError with the invalid fields in 'fields'. A malformed JSON body or a non-numeric id instead returns Spring Boot's default error body {timestamp, status, error, path}",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @PostMapping
    public ResponseEntity<EventResponse> create(@Valid @RequestBody EventRequest request) {
        EventResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Change an event")
    @ApiResponse(responseCode = "200", description = "The updated event")
    @ApiResponse(responseCode = "400", description = "Validation failed: ApiError with the invalid fields in 'fields'. A malformed JSON body or a non-numeric id instead returns Spring Boot's default error body {timestamp, status, error, path}",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Unknown event",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @PutMapping("/{id}")
    public EventResponse update(@PathVariable Long id, @Valid @RequestBody EventRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Remove an event and its ticket types")
    @ApiResponse(responseCode = "204", description = "Event removed")
    @ApiResponse(responseCode = "400", description = "Non-numeric id: Spring Boot's default error body {timestamp, status, error, path}", content = @Content)
    @ApiResponse(responseCode = "404", description = "Unknown event",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
