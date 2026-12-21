package com.frontline.tickets.exception;

/** The {@code Idempotency-Key} header is missing, blank or too long. Mapped to 400. */
public class InvalidIdempotencyKeyException extends RuntimeException {
    public InvalidIdempotencyKeyException(String message) { super(message); }
}
