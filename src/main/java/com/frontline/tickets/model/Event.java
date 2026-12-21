package com.frontline.tickets.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "event")
public class Event {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private String venue;
    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    /** For JPA only. */
    protected Event() {
    }

    public Event(Long id, String name, String venue, LocalDateTime startsAt) {
        this.id = id;
        this.name = name;
        this.venue = venue;
        this.startsAt = startsAt;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getVenue() { return venue; }
    public LocalDateTime getStartsAt() { return startsAt; }
}
