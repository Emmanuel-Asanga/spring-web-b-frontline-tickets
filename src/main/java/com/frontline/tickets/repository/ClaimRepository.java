package com.frontline.tickets.repository;

import com.frontline.tickets.model.Claim;
import com.frontline.tickets.model.ClaimFingerprint;
import com.frontline.tickets.model.IdempotencyKey;
import com.frontline.tickets.model.IdempotencyRecord;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * In-memory, append-only store of claims and of the idempotency keys that produced them.
 *
 * <p>Like the rest of this application, the data lives in memory and is lost when the application
 * restarts; it is not durable storage. Within a running application it gives two guarantees a
 * database would give with constraints: an idempotency key and a ticket reference can each be
 * recorded only once, and a save is all-or-nothing (every check runs before anything is written).
 * All methods synchronise on this repository, so readers never see a half-written claim.
 */
@Repository
public class ClaimRepository {

    private final Map<Long, Claim> claims = new HashMap<>();
    private final Map<String, IdempotencyRecord> keys = new HashMap<>();
    private final Map<Long, Integer> issuedByTicketType = new HashMap<>();
    private final Set<String> ticketReferences = new HashSet<>();
    private long sequence;

    /**
     * Stores a new claim together with the key and request fingerprint that produced it.
     *
     * @throws IllegalStateException if the key or ticket reference was already recorded; nothing is stored then
     */
    public synchronized Claim save(Claim claim, IdempotencyKey key, ClaimFingerprint fingerprint) {
        if (keys.containsKey(key.value())) {
            throw new IllegalStateException("Idempotency key already recorded");
        }
        if (ticketReferences.contains(claim.getTicketReference())) {
            throw new IllegalStateException("Ticket reference already issued");
        }
        Claim saved = claim.withId(++sequence);
        claims.put(saved.getId(), saved);
        keys.put(key.value(), new IdempotencyRecord(saved.getId(), fingerprint));
        ticketReferences.add(saved.getTicketReference());
        issuedByTicketType.merge(saved.getTicketTypeId(), 1, Integer::sum);
        return saved;
    }

    public synchronized Optional<Claim> findById(Long id) { return Optional.ofNullable(claims.get(id)); }

    public synchronized Optional<IdempotencyRecord> findByIdempotencyKey(IdempotencyKey key) {
        return Optional.ofNullable(keys.get(key.value()));
    }

    /** Number of tickets issued so far for a ticket type; used to enforce its capacity. */
    public synchronized int countIssuedByTicketTypeId(Long ticketTypeId) {
        return issuedByTicketType.getOrDefault(ticketTypeId, 0);
    }

    public synchronized boolean existsByTicketReference(String ticketReference) {
        return ticketReferences.contains(ticketReference);
    }

    public synchronized int count() { return claims.size(); }
}
