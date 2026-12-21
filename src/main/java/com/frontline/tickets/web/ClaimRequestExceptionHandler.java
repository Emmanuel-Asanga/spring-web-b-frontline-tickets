package com.frontline.tickets.web;

import com.frontline.tickets.controller.ClaimController;
import com.frontline.tickets.web.GlobalExceptionHandler.ApiError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.Map;

/**
 * Gives malformed claim requests the same {@link ApiError} shape as every other claim error.
 *
 * <p>Deliberately limited to {@link ClaimController}: the existing endpoints keep the error
 * responses the website already receives for these cases (design note, assumption A6).
 */
@RestControllerAdvice(assignableTypes = ClaimController.class)
public class ClaimRequestExceptionHandler {

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> unreadableBody(HttpMessageNotReadableException ex) {
        return badRequest("Malformed request body", Map.of());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> wrongType(MethodArgumentTypeMismatchException ex) {
        return badRequest("Invalid request", Map.of(ex.getName(), "must be a number"));
    }

    private static ResponseEntity<ApiError> badRequest(String message, Map<String, String> fields) {
        HttpStatus status = HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status)
                .body(new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), message, fields));
    }
}
