package com.frontline.tickets;

import com.frontline.tickets.support.MutableClock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Improvement beyond the brief: sales close when the event starts (design note, section 8).
// Event 1 "Highlife Night" starts 2026-12-19 20:00, local time at the venue (Africa/Accra).
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ClaimSalesWindowTest {

    private static final String HIGHLIFE_GA = "/api/events/1/ticket-types/1/claims";
    private static final String AMA = "{\"buyerName\":\"Ama Mensah\",\"buyerEmail\":\"ama@example.com\"}";
    private static final LocalDateTime STARTS_AT = LocalDateTime.of(2026, 12, 19, 20, 0);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MutableClock clock;

    @Test
    void sellsATicketOneSecondBeforeTheEventStarts() throws Exception {
        clock.setLocal(STARTS_AT.minusSeconds(1));

        claim("last-second-buyer").andExpect(status().isCreated());
    }

    @Test
    void refusesAClaimAtTheExactStartTime() throws Exception {
        clock.setLocal(STARTS_AT);

        claim("on-time-buyer")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message")
                        .value("Event 1 started at 2026-12-19T20:00; its tickets can no longer be claimed"));
    }

    @Test
    void refusesAClaimAfterTheEventHasStartedAndStoresNothing() throws Exception {
        clock.setLocal(STARTS_AT.plusDays(2));

        claim("late-buyer").andExpect(status().isConflict());

        mockMvc.perform(get("/api/claims/1")).andExpect(status().isNotFound());
    }

    @Test
    void aRetryAfterTheStartStillReturnsTheTicketBoughtBefore() throws Exception {
        clock.setLocal(STARTS_AT.minusMinutes(5));
        claim("bought-in-time").andExpect(status().isCreated());

        clock.setLocal(STARTS_AT.plusMinutes(30));

        claim("bought-in-time")
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void otherEventsStillSellAfterOneHasStarted() throws Exception {
        clock.setLocal(STARTS_AT.plusHours(1));

        mockMvc.perform(post("/api/events/2/ticket-types/3/claims").header("Idempotency-Key", "kumasi-buyer")
                        .contentType(MediaType.APPLICATION_JSON).content(AMA))
                .andExpect(status().isCreated());
    }

    @Test
    void recordsTheClaimTimeFromTheApplicationClock() throws Exception {
        clock.setLocal(STARTS_AT.minusHours(3));

        claim("timed-buyer")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.claimedAt").value("2026-12-19T17:00:00Z"));
    }

    private ResultActions claim(String idempotencyKey) throws Exception {
        return mockMvc.perform(post(HIGHLIFE_GA).header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON).content(AMA));
    }
}
