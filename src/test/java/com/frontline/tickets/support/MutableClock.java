package com.frontline.tickets.support;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** A clock that tests can move, so time-dependent rules are tested at exact moments. */
public class MutableClock extends Clock {

    private final ZoneId zone;
    private volatile Instant now;

    public MutableClock(Instant now, ZoneId zone) {
        this.now = now;
        this.zone = zone;
    }

    /** Sets the time to a local date-time in this clock's time zone. */
    public void setLocal(LocalDateTime localTime) {
        this.now = localTime.atZone(zone).toInstant();
    }

    @Override
    public ZoneId getZone() { return zone; }

    @Override
    public Clock withZone(ZoneId newZone) { return Clock.fixed(now, newZone); }

    @Override
    public Instant instant() { return now; }
}
