package com.frontline.tickets.model;

import com.frontline.tickets.exception.InvalidIdempotencyKeyException;

/**
 * The client-generated value sent in the {@code Idempotency-Key} header. The client sends the same
 * key when it retries the same purchase attempt, and a new key for a new purchase.
 */
public record IdempotencyKey(String value) {

    public static final String HEADER = "Idempotency-Key";
    public static final int MAX_LENGTH = 255;

    public IdempotencyKey {
        if (value == null || value.isBlank()) {
            throw new InvalidIdempotencyKeyException("must not be blank");
        }
        if (value.length() > MAX_LENGTH) {
            throw new InvalidIdempotencyKeyException("size must be between 1 and " + MAX_LENGTH);
        }
    }
}
