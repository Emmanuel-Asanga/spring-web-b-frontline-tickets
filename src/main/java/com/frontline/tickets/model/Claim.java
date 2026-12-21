package com.frontline.tickets.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One ticket issued to one buyer for one ticket type of one event.
 *
 * <p>A claim is a historical record: it is never edited or deleted, and the class offers no way to
 * change it. The event name, ticket type name and price are copied in at the moment of claiming,
 * so the record still reads correctly after the event or ticket type is changed or deleted through
 * the existing endpoints. The idempotency key that produced it is stored with it, and the database
 * allows each key only once.
 */
@Entity
@Table(name = "claim")
public class Claim {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "ticket_reference", nullable = false, updatable = false)
    private String ticketReference;
    @Column(name = "idempotency_key", nullable = false, updatable = false)
    private String idempotencyKey;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ClaimStatus status;
    @Column(name = "event_id", nullable = false, updatable = false)
    private Long eventId;
    @Column(name = "event_name", nullable = false, updatable = false)
    private String eventName;
    @Column(name = "ticket_type_id", nullable = false, updatable = false)
    private Long ticketTypeId;
    @Column(name = "ticket_type_name", nullable = false, updatable = false)
    private String ticketTypeName;
    @Column(nullable = false, updatable = false)
    private BigDecimal price;
    @Column(name = "buyer_name", nullable = false, updatable = false)
    private String buyerName;
    @Column(name = "buyer_email", nullable = false, updatable = false)
    private String buyerEmail;
    @Column(name = "claimed_at", nullable = false, updatable = false)
    private Instant claimedAt;

    /** For JPA only. */
    protected Claim() {
    }

    public Claim(String ticketReference, String idempotencyKey, ClaimStatus status,
                 Long eventId, String eventName, Long ticketTypeId, String ticketTypeName, BigDecimal price,
                 String buyerName, String buyerEmail, Instant claimedAt) {
        this.ticketReference = ticketReference;
        this.idempotencyKey = idempotencyKey;
        this.status = status;
        this.eventId = eventId;
        this.eventName = eventName;
        this.ticketTypeId = ticketTypeId;
        this.ticketTypeName = ticketTypeName;
        this.price = price;
        this.buyerName = buyerName;
        this.buyerEmail = buyerEmail;
        this.claimedAt = claimedAt;
    }

    /** The request details this claim was issued for, used to recognise a retry of the same request. */
    public ClaimFingerprint fingerprint() {
        return ClaimFingerprint.of(eventId, ticketTypeId, buyerName, buyerEmail);
    }

    public Long getId() { return id; }
    public String getTicketReference() { return ticketReference; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public ClaimStatus getStatus() { return status; }
    public Long getEventId() { return eventId; }
    public String getEventName() { return eventName; }
    public Long getTicketTypeId() { return ticketTypeId; }
    public String getTicketTypeName() { return ticketTypeName; }
    public BigDecimal getPrice() { return price; }
    public String getBuyerName() { return buyerName; }
    public String getBuyerEmail() { return buyerEmail; }
    public Instant getClaimedAt() { return claimedAt; }
}
