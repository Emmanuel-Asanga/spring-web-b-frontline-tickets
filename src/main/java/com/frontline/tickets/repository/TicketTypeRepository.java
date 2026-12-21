package com.frontline.tickets.repository;

import com.frontline.tickets.model.TicketType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TicketTypeRepository extends JpaRepository<TicketType, Long> {

    /** All ticket types in id order, as the API has always listed them. */
    @Override
    @Query("select t from TicketType t order by t.id")
    List<TicketType> findAll();

    /** An event's ticket types in id order. */
    @Query("select t from TicketType t where t.eventId = :eventId order by t.id")
    List<TicketType> findByEventId(@Param("eventId") Long eventId);

    /**
     * Reads a ticket type and locks its row until the current transaction ends (PostgreSQL:
     * SELECT ... FOR NO KEY UPDATE).
     * Claims for the same ticket type therefore run one after another, which is what makes the
     * "tickets left?" check and the new claim safe against buyers racing for the last ticket.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TicketType t where t.id = :id")
    Optional<TicketType> findByIdForUpdate(@Param("id") Long id);
}
