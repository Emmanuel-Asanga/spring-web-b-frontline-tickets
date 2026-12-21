package com.frontline.tickets.model;

/**
 * Lifecycle state of a claim. Only {@code ISSUED} exists today; the field is there so that a later
 * state (for example a cancellation) can be recorded as a new status instead of deleting history.
 */
public enum ClaimStatus {
    ISSUED
}
