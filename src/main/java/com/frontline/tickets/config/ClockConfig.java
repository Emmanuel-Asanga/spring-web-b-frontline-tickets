package com.frontline.tickets.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * The application's clock. Event start times are stored without a time zone and mean local time at
 * the venues, so "now" is read in the platform's time zone (frontline.time-zone, Africa/Accra by
 * default). Services take the time from this bean rather than from the system, so tests can set it.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock(@Value("${frontline.time-zone:Africa/Accra}") ZoneId timeZone) {
        return Clock.system(timeZone);
    }
}
