package com.frontline.tickets.model;

import java.util.Locale;

/**
 * The request details that decide whether a repeated idempotency key is a genuine retry (same
 * details) or a misuse of the key (different details). Names are compared after trimming; email
 * addresses are compared case-insensitively, because {@code Ama@Example.com} and
 * {@code ama@example.com} reach the same buyer.
 */
public record ClaimFingerprint(Long eventId, Long ticketTypeId, String buyerName, String buyerEmail) {

    public static ClaimFingerprint of(Long eventId, Long ticketTypeId, String buyerName, String buyerEmail) {
        return new ClaimFingerprint(eventId, ticketTypeId, buyerName.trim(), buyerEmail.trim().toLowerCase(Locale.ROOT));
    }
}
