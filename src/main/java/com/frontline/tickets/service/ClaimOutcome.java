package com.frontline.tickets.service;

import com.frontline.tickets.dto.ClaimResponse;

/**
 * Result of a claim request: the claim, and whether it was replayed from an earlier request with
 * the same idempotency key ({@code true}) or created by this request ({@code false}).
 */
public record ClaimOutcome(ClaimResponse claim, boolean replayed) {
}
