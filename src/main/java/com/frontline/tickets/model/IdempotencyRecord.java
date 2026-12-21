package com.frontline.tickets.model;

/** What the server remembers about a used idempotency key: the claim it produced and the request that produced it. */
public record IdempotencyRecord(Long claimId, ClaimFingerprint fingerprint) {
}
