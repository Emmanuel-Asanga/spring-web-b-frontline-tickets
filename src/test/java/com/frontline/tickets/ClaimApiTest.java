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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// The contract for claiming a ticket (docs/API-DESIGN.md).
// Seed data: event 2 "Tech in Kumasi" has ticket type 3 "Conference pass", 300.00, capacity 5.
// Event 1 has ticket types 1 and 2. Idempotency keys here are plain labels, not secrets.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ClaimApiTest {

    private static final String CLAIMS = "/api/events/2/ticket-types/3/claims";
    private static final String AMA = "{\"buyerName\":\"Ama Mensah\",\"buyerEmail\":\"ama@example.com\"}";
    private static final String KOFI = "{\"buyerName\":\"Kofi Boateng\",\"buyerEmail\":\"kofi@example.com\"}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MutableClock clock;

    // --- Successful claims -------------------------------------------------------------------

    @Test
    void issuesATicket() throws Exception {
        claim(CLAIMS, "first-purchase", AMA)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/claims/1")))
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.ticketReference").value(matchesPattern("FT-[A-Z2-9]{8}")))
                .andExpect(jsonPath("$.status").value("ISSUED"))
                .andExpect(jsonPath("$.eventId").value(2))
                .andExpect(jsonPath("$.eventName").value("Tech in Kumasi"))
                .andExpect(jsonPath("$.ticketTypeId").value(3))
                .andExpect(jsonPath("$.ticketTypeName").value("Conference pass"))
                .andExpect(jsonPath("$.price").value(300.0))
                .andExpect(jsonPath("$.buyerName").value("Ama Mensah"))
                .andExpect(jsonPath("$.buyerEmail").value("ama@example.com"))
                .andExpect(jsonPath("$.claimedAt").exists());
    }

    @Test
    void readsAnIssuedClaimFromItsLocation() throws Exception {
        claim(CLAIMS, "first-purchase", AMA).andExpect(status().isCreated());

        mockMvc.perform(get("/api/claims/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.buyerName").value("Ama Mensah"));
    }

    // --- Retry safety --------------------------------------------------------------------------

    @Test
    void returnsTheOriginalClaimWhenTheSameRequestIsRetried() throws Exception {
        String reference = ticketReference(claim(CLAIMS, "retried-purchase", AMA).andExpect(status().isCreated()));

        claim(CLAIMS, "retried-purchase", AMA)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/claims/1")))
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.ticketReference").value(reference));

        mockMvc.perform(get("/api/claims/2")).andExpect(status().isNotFound());
    }

    @Test
    void aRetryReturnsExactlyTheSameBodyEvenWhenTheClockHasNanoseconds() throws Exception {
        // PostgreSQL stores timestamps to the microsecond; a clock reading with nanoseconds must
        // not make the first response differ from the replay and from a later read.
        clock.setLocal(LocalDateTime.of(2026, 12, 1, 12, 0, 0, 123_456_789));

        String first = claim(CLAIMS, "precise-purchase", AMA).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String replayed = claim(CLAIMS, "precise-purchase", AMA)
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andReturn().getResponse().getContentAsString();
        String readBack = mockMvc.perform(get("/api/claims/1")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(replayed).isEqualTo(first);
        assertThat(readBack).isEqualTo(first);
    }

    @Test
    void retriesDoNotUseUpTickets() throws Exception {
        claim(CLAIMS, "retried-purchase", AMA).andExpect(status().isCreated());
        for (int retry = 0; retry < 3; retry++) {
            claim(CLAIMS, "retried-purchase", AMA).andExpect(header().string("Idempotent-Replayed", "true"));
        }

        // Capacity is 5: the four retries above must have left four tickets for other buyers.
        for (int buyer = 2; buyer <= 5; buyer++) {
            claim(CLAIMS, "buyer-" + buyer, buyer(buyer)).andExpect(status().isCreated());
        }
        claim(CLAIMS, "buyer-6", buyer(6)).andExpect(status().isConflict());
    }

    @Test
    void treatsTheSameEmailInDifferentCaseAsTheSameRequest() throws Exception {
        claim(CLAIMS, "retried-purchase", AMA).andExpect(status().isCreated());

        claim(CLAIMS, "retried-purchase", "{\"buyerName\":\"Ama Mensah\",\"buyerEmail\":\"AMA@Example.com\"}")
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void retryAfterSellOutStillReturnsTheOriginalTicket() throws Exception {
        claim(CLAIMS, "early-buyer", AMA).andExpect(status().isCreated());
        for (int buyer = 2; buyer <= 5; buyer++) {
            claim(CLAIMS, "buyer-" + buyer, buyer(buyer)).andExpect(status().isCreated());
        }

        claim(CLAIMS, "early-buyer", AMA)
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void rejectsTheSameKeyWithDifferentDetails() throws Exception {
        claim(CLAIMS, "shared-key", AMA).andExpect(status().isCreated());

        claim(CLAIMS, "shared-key", KOFI)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.message").value(containsString("Idempotency-Key")));
        claim("/api/events/1/ticket-types/1/claims", "shared-key", AMA)
                .andExpect(status().isUnprocessableContent());

        mockMvc.perform(get("/api/claims/2")).andExpect(status().isNotFound());
    }

    @Test
    void refusedRequestsDoNotUseUpTheKey() throws Exception {
        claim("/api/events/2/ticket-types/99/claims", "first-attempt", AMA).andExpect(status().isNotFound());

        claim(CLAIMS, "first-attempt", AMA)
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotent-Replayed"));
    }

    // --- Sold out ------------------------------------------------------------------------------

    @Test
    void refusesAClaimWhenTheTicketTypeIsSoldOut() throws Exception {
        for (int buyer = 1; buyer <= 5; buyer++) {
            claim(CLAIMS, "buyer-" + buyer, buyer(buyer)).andExpect(status().isCreated());
        }

        claim(CLAIMS, "buyer-6", buyer(6))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Ticket type 3 for event 2 is sold out"));
    }

    // --- Unknown resources ---------------------------------------------------------------------

    @Test
    void refusesAClaimForAnUnknownEvent() throws Exception {
        claim("/api/events/99/ticket-types/3/claims", "unknown-event", AMA)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Event 99 not found"));
    }

    @Test
    void refusesAClaimForAnUnknownTicketType() throws Exception {
        claim("/api/events/2/ticket-types/99/claims", "unknown-type", AMA)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Ticket type 99 not found for event 2"));
    }

    @Test
    void refusesAClaimForAnotherEventsTicketType() throws Exception {
        claim("/api/events/1/ticket-types/3/claims", "wrong-event", AMA).andExpect(status().isNotFound());
    }

    @Test
    void doesNotFindAnUnknownClaim() throws Exception {
        mockMvc.perform(get("/api/claims/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Claim 99 not found"));
    }

    // --- Invalid input -------------------------------------------------------------------------

    @Test
    void rejectsInvalidBuyerDetailsWithFieldErrors() throws Exception {
        claim(CLAIMS, "invalid-body", "{\"buyerName\":\"\",\"buyerEmail\":\"not-an-email\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.buyerName").exists())
                .andExpect(jsonPath("$.fields.buyerEmail").exists());
        claim(CLAIMS, "empty-body", "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.buyerName").exists())
                .andExpect(jsonPath("$.fields.buyerEmail").exists());
    }

    @Test
    void requiresAnIdempotencyKey() throws Exception {
        mockMvc.perform(post(CLAIMS).contentType(MediaType.APPLICATION_JSON).content(AMA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").value("must not be blank"));
        claim(CLAIMS, "   ", AMA)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());
        claim(CLAIMS, "k".repeat(256), AMA)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());

        mockMvc.perform(get("/api/claims/1")).andExpect(status().isNotFound());
    }

    @Test
    void rejectsAMalformedBodyWithTheStandardErrorShape() throws Exception {
        claim(CLAIMS, "malformed", "{\"buyerName\": ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }

    @Test
    void rejectsANonNumericIdWithTheStandardErrorShape() throws Exception {
        claim("/api/events/abc/ticket-types/3/claims", "bad-id", AMA)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.eventId").value("must be a number"));
    }

    // --- History and the existing endpoints ----------------------------------------------------

    @Test
    void claimKeepsWhatWasBoughtAfterTheTicketTypeIsEditedAndDeleted() throws Exception {
        claim(CLAIMS, "kept-history", AMA).andExpect(status().isCreated());

        mockMvc.perform(put("/api/events/2/ticket-types/3").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Renamed pass\",\"price\":999.00,\"capacity\":5}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/claims/1"))
                .andExpect(jsonPath("$.ticketTypeName").value("Conference pass"))
                .andExpect(jsonPath("$.price").value(300.0));

        mockMvc.perform(delete("/api/events/2/ticket-types/3")).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/events/2")).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/claims/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventName").value("Tech in Kumasi"))
                .andExpect(jsonPath("$.ticketTypeName").value("Conference pass"));
    }

    @Test
    void loweringCapacityBelowIssuedTicketsKeepsThemAndRefusesNewClaims() throws Exception {
        claim(CLAIMS, "buyer-1", buyer(1)).andExpect(status().isCreated());
        claim(CLAIMS, "buyer-2", buyer(2)).andExpect(status().isCreated());

        mockMvc.perform(put("/api/events/2/ticket-types/3").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Conference pass\",\"price\":300.00,\"capacity\":1}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/claims/1")).andExpect(status().isOk());
        mockMvc.perform(get("/api/claims/2")).andExpect(status().isOk());
        claim(CLAIMS, "buyer-3", buyer(3)).andExpect(status().isConflict());
    }

    @Test
    void existingEndpointsKeepTheirOwnMalformedBodyResponse() throws Exception {
        mockMvc.perform(post("/api/events").contentType(MediaType.APPLICATION_JSON).content("{\"name\": "))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("Malformed request body"))));
    }

    // --- Helpers -------------------------------------------------------------------------------

    private ResultActions claim(String uri, String idempotencyKey, String body) throws Exception {
        return mockMvc.perform(post(uri).header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String buyer(int n) {
        return "{\"buyerName\":\"Buyer " + n + "\",\"buyerEmail\":\"buyer" + n + "@example.com\"}";
    }

    private static String ticketReference(ResultActions result) throws Exception {
        String json = result.andReturn().getResponse().getContentAsString();
        int start = json.indexOf("FT-");
        return json.substring(start, start + 11);
    }
}
