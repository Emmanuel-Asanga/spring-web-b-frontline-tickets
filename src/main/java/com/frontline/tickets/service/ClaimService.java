package com.frontline.tickets.service;

import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.dto.ClaimResponse;
import com.frontline.tickets.dto.EventResponse;
import com.frontline.tickets.dto.TicketTypeResponse;
import com.frontline.tickets.exception.IdempotencyKeyReusedException;
import com.frontline.tickets.exception.NotFoundException;
import com.frontline.tickets.exception.SoldOutException;
import com.frontline.tickets.model.Claim;
import com.frontline.tickets.model.ClaimFingerprint;
import com.frontline.tickets.model.ClaimStatus;
import com.frontline.tickets.model.IdempotencyKey;
import com.frontline.tickets.model.IdempotencyRecord;
import com.frontline.tickets.repository.ClaimRepository;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Issues tickets. This class owns the claim rules: retry safety, sold-out refusal and protection
 * against overselling.
 *
 * <p>Every claim runs inside one lock, from the idempotency-key lookup to the save. Two things
 * follow. Two copies of the same request cannot both create a claim: the second waits, then finds
 * the key recorded by the first and replays it. And two buyers cannot both take the last ticket:
 * the stock check and the save happen with no other claim in between. A single lock serialises all
 * claims in this application instance; that is deliberate for an in-memory store, and the lock
 * would be replaced by database transactions and constraints if claims moved to a database.
 */
@Service
public class ClaimService {

    private static final char[] REFERENCE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int REFERENCE_LENGTH = 8;

    private final ClaimRepository claims;
    private final EventService events;
    private final TicketTypeService ticketTypes;
    private final ReentrantLock claimLock = new ReentrantLock();
    private final SecureRandom random = new SecureRandom();

    public ClaimService(ClaimRepository claims, EventService events, TicketTypeService ticketTypes) {
        this.claims = claims;
        this.events = events;
        this.ticketTypes = ticketTypes;
    }

    public ClaimOutcome claim(Long eventId, Long ticketTypeId, IdempotencyKey key, ClaimRequest request) {
        ClaimFingerprint fingerprint = ClaimFingerprint.of(eventId, ticketTypeId, request.buyerName(), request.buyerEmail());
        claimLock.lock();
        try {
            // 1. The key is checked before anything else, so a retry always gets its original result,
            //    even if the ticket type has since sold out or been deleted.
            Optional<IdempotencyRecord> previous = claims.findByIdempotencyKey(key);
            if (previous.isPresent()) {
                return replay(previous.get(), fingerprint);
            }

            // 2. The event and ticket type must exist, and the ticket type must belong to the event.
            EventResponse event = events.get(eventId);
            TicketTypeResponse ticketType = ticketTypes.get(eventId, ticketTypeId);

            // 3. Refuse when every ticket of this type has been issued.
            if (claims.countIssuedByTicketTypeId(ticketTypeId) >= ticketType.capacity()) {
                throw new SoldOutException("Ticket type " + ticketTypeId + " for event " + eventId + " is sold out");
            }

            // 4. Record the claim and its key together. Nothing was written before this point,
            //    so every refusal above leaves the system exactly as it was.
            Claim issued = new Claim(null, newTicketReference(), ClaimStatus.ISSUED,
                    event.id(), event.name(), ticketType.id(), ticketType.name(), ticketType.price(),
                    request.buyerName().trim(), request.buyerEmail().trim(), Instant.now());
            return new ClaimOutcome(toResponse(claims.save(issued, key, fingerprint)), false);
        } finally {
            claimLock.unlock();
        }
    }

    public ClaimResponse get(Long id) {
        return claims.findById(id).map(ClaimService::toResponse)
                .orElseThrow(() -> new NotFoundException("Claim " + id + " not found"));
    }

    private ClaimOutcome replay(IdempotencyRecord previous, ClaimFingerprint fingerprint) {
        if (!previous.fingerprint().equals(fingerprint)) {
            throw new IdempotencyKeyReusedException(
                    "Idempotency-Key has already been used for a different request; use a new key for a new purchase");
        }
        Claim original = claims.findById(previous.claimId())
                .orElseThrow(() -> new IllegalStateException("Claim " + previous.claimId() + " recorded for a key is missing"));
        return new ClaimOutcome(toResponse(original), true);
    }

    /** A random, hard-to-guess reference such as FT-7Q2K9XWD; look-alike characters (0/O, 1/I) are left out. */
    private String newTicketReference() {
        String reference;
        do {
            StringBuilder builder = new StringBuilder("FT-");
            for (int i = 0; i < REFERENCE_LENGTH; i++) {
                builder.append(REFERENCE_ALPHABET[random.nextInt(REFERENCE_ALPHABET.length)]);
            }
            reference = builder.toString();
        } while (claims.existsByTicketReference(reference));
        return reference;
    }

    static ClaimResponse toResponse(Claim c) {
        return new ClaimResponse(c.getId(), c.getTicketReference(), c.getStatus(), c.getEventId(), c.getEventName(),
                c.getTicketTypeId(), c.getTicketTypeName(), c.getPrice(), c.getBuyerName(), c.getBuyerEmail(),
                c.getClaimedAt());
    }
}
