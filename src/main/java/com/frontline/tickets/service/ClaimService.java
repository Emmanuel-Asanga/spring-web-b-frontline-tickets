package com.frontline.tickets.service;

import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.dto.ClaimResponse;
import com.frontline.tickets.dto.EventResponse;
import com.frontline.tickets.exception.IdempotencyKeyReusedException;
import com.frontline.tickets.exception.NotFoundException;
import com.frontline.tickets.exception.SalesClosedException;
import com.frontline.tickets.exception.SoldOutException;
import com.frontline.tickets.model.Claim;
import com.frontline.tickets.model.ClaimFingerprint;
import com.frontline.tickets.model.ClaimStatus;
import com.frontline.tickets.model.IdempotencyKey;
import com.frontline.tickets.model.TicketType;
import com.frontline.tickets.repository.ClaimRepository;
import com.frontline.tickets.repository.TicketTypeRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * Issues tickets. This class owns the claim rules: retry safety, sold-out refusal, closing sales
 * when the event starts, and protection against overselling.
 *
 * <p>Claims close when the event starts (time from the application {@link Clock}).
 *
 * <p>Each claim runs in one database transaction, so it either completes fully or leaves nothing
 * behind. Inside it, the ticket type's row is locked before its tickets are counted, so claims for
 * the same ticket type run one after another and two buyers cannot both take the last ticket. The
 * unique constraint on the idempotency key is the final guard: if two copies of one request still
 * reach the insert together, the database keeps one, and the other is answered from it.
 */
@Service
public class ClaimService {

    private static final char[] REFERENCE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int REFERENCE_LENGTH = 8;

    private final ClaimRepository claims;
    private final TicketTypeRepository ticketTypeRows;
    private final EventService events;
    private final TicketTypeService ticketTypes;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public ClaimService(ClaimRepository claims, TicketTypeRepository ticketTypeRows, EventService events,
                        TicketTypeService ticketTypes, TransactionTemplate transactions, Clock clock) {
        this.claims = claims;
        this.ticketTypeRows = ticketTypeRows;
        this.events = events;
        this.ticketTypes = ticketTypes;
        this.transactions = transactions;
        this.clock = clock;
    }

    public ClaimOutcome claim(Long eventId, Long ticketTypeId, IdempotencyKey key, ClaimRequest request) {
        ClaimFingerprint fingerprint = ClaimFingerprint.of(eventId, ticketTypeId, request.buyerName(), request.buyerEmail());
        try {
            return transactions.execute(status -> claimInTransaction(eventId, ticketTypeId, key, request, fingerprint));
        } catch (DataIntegrityViolationException collision) {
            // Another request with the same key committed between our lookup and our insert. Our
            // transaction has been rolled back, so nothing of it remains; answer from the winner.
            return transactions.execute(status -> claims.findByIdempotencyKey(key.value())
                    .map(winner -> replay(winner, fingerprint))
                    .orElseThrow(() -> collision));
        }
    }

    public ClaimResponse get(Long id) {
        return claims.findById(id).map(ClaimService::toResponse)
                .orElseThrow(() -> new NotFoundException("Claim " + id + " not found"));
    }

    private ClaimOutcome claimInTransaction(Long eventId, Long ticketTypeId, IdempotencyKey key,
                                            ClaimRequest request, ClaimFingerprint fingerprint) {
        // 1. The key is checked before anything else, so a retry always gets its original result,
        //    even if the ticket type has since sold out or been deleted.
        Optional<Claim> previous = claims.findByIdempotencyKey(key.value());
        if (previous.isPresent()) {
            return replay(previous.get(), fingerprint);
        }

        // 2. The event and ticket type must exist, and the ticket type must belong to the event
        //    (same rules and messages as the existing endpoints).
        EventResponse event = events.get(eventId);
        ticketTypes.get(eventId, ticketTypeId);

        // 3. Lock the ticket type's row: other claims for it wait here until this transaction ends.
        TicketType ticketType = ticketTypeRows.findByIdForUpdate(ticketTypeId)
                .orElseThrow(() -> new NotFoundException("Ticket type " + ticketTypeId + " not found for event " + eventId));

        // 4. A copy of this request for the same ticket type may have finished while we waited.
        previous = claims.findByIdempotencyKey(key.value());
        if (previous.isPresent()) {
            return replay(previous.get(), fingerprint);
        }

        // 5. Sales close when the event starts: a claim at or after the start time is refused.
        //    Checked after the second key lookup, so a purchase completed just before the start is
        //    still returned to its retry rather than refused.
        if (!LocalDateTime.now(clock).isBefore(event.startsAt())) {
            throw new SalesClosedException("Event " + eventId + " started at " + event.startsAt()
                    + "; its tickets can no longer be claimed");
        }

        // 6. Refuse when every ticket of this type has been issued.
        if (claims.countByTicketTypeId(ticketTypeId) >= ticketType.getCapacity()) {
            throw new SoldOutException("Ticket type " + ticketTypeId + " for event " + eventId + " is sold out");
        }

        // 7. Record the claim. saveAndFlush sends the INSERT now, so a duplicate key is detected
        //    inside this transaction rather than at commit.
        Claim claim = new Claim(newTicketReference(), key.value(), ClaimStatus.ISSUED,
                event.id(), event.name(), ticketType.getId(), ticketType.getName(), ticketType.getPrice(),
                request.buyerName().trim(), request.buyerEmail().trim(), claimTime());
        return new ClaimOutcome(toResponse(claims.saveAndFlush(claim)), false);
    }

    /**
     * Now, to the microsecond: the precision PostgreSQL stores. The first response is built from the
     * value saved, while replays and reads return the stored value, so both must be identical.
     */
    private Instant claimTime() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private ClaimOutcome replay(Claim original, ClaimFingerprint fingerprint) {
        if (!original.fingerprint().equals(fingerprint)) {
            throw new IdempotencyKeyReusedException(
                    "Idempotency-Key has already been used for a different request; use a new key for a new purchase");
        }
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
