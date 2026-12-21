package com.frontline.tickets.support;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Test-only: replaces the system clock with a {@link MutableClock}. Every test context starts on
 * 1 December 2026, 12:00 Accra time, before both seeded events, so the tests do not depend on the
 * real date and do not start failing once a seeded event's date has passed.
 */
@Configuration
public class TestClockConfiguration {

    public static final ZoneId ACCRA = ZoneId.of("Africa/Accra");
    public static final LocalDateTime DEFAULT_NOW = LocalDateTime.of(2026, 12, 1, 12, 0);

    @Bean
    @Primary
    MutableClock testClock() {
        return new MutableClock(DEFAULT_NOW.atZone(ACCRA).toInstant(), ACCRA);
    }
}
