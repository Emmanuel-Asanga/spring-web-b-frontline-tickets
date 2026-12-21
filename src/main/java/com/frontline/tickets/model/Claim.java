package com.frontline.tickets.model;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One ticket issued to one buyer for one ticket type of one event.
 *
 * <p>A claim is a historical record: it is immutable and never edited or deleted. The event name,
 * ticket type name and price are copied in at the moment of claiming, so the record still reads
 * correctly after the event or ticket type is changed or deleted through the existing endpoints.
 */
public class Claim {
    private final Long id;
    private final String ticketReference;
    private final ClaimStatus status;
    private final Long eventId;
    private final String eventName;
    private final Long ticketTypeId;
    private final String ticketTypeName;
    private final BigDecimal price;
    private final String buyerName;
    private final String buyerEmail;
    private final Instant claimedAt;

    public Claim(Long id, String ticketReference, ClaimStatus status,
                 Long eventId, String eventName, Long ticketTypeId, String ticketTypeName, BigDecimal price,
                 String buyerName, String buyerEmail, Instant claimedAt) {
        this.id = id;
        this.ticketReference = ticketReference;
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

    /** A copy of this claim carrying the identifier assigned by the repository. */
    public Claim withId(Long newId) {
        return new Claim(newId, ticketReference, status, eventId, eventName, ticketTypeId, ticketTypeName, price,
                buyerName, buyerEmail, claimedAt);
    }

    public Long getId() { return id; }
    public String getTicketReference() { return ticketReference; }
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
