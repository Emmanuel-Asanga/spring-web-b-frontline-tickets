package com.frontline.tickets.repository;

import com.frontline.tickets.model.Claim;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Claims stored in PostgreSQL. Claims are only ever added; the service never updates or deletes
 * them. The database enforces that an idempotency key and a ticket reference are each used once.
 */
public interface ClaimRepository extends JpaRepository<Claim, Long> {

    Optional<Claim> findByIdempotencyKey(String idempotencyKey);

    /** Number of tickets issued so far for a ticket type; used to enforce its capacity. */
    long countByTicketTypeId(Long ticketTypeId);

    boolean existsByTicketReference(String ticketReference);
}
