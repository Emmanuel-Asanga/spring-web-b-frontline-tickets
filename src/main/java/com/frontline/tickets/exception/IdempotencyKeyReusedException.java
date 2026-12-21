package com.frontline.tickets.exception;

/** An idempotency key that already produced a claim was sent with different request details. Mapped to 422. */
public class IdempotencyKeyReusedException extends RuntimeException {
    public IdempotencyKeyReusedException(String message) { super(message); }
}
