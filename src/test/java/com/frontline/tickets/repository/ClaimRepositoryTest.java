package com.frontline.tickets.repository;

import com.frontline.tickets.model.Claim;
import com.frontline.tickets.model.ClaimStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// What the database itself guarantees, independent of the service: an idempotency key and a
// ticket reference can each be stored once, and a claim outlives its event and ticket type.
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ClaimRepositoryTest {

    @Autowired
    private ClaimRepository claims;

    @Autowired
    private EventRepository events;

    @Test
    void storesAClaimAndCountsItAgainstItsTicketType() {
        Claim saved = claims.saveAndFlush(claim("FT-AAAA2222", "key-one"));

        assertThat(saved.getId()).isNotNull();
        assertThat(claims.findByIdempotencyKey("key-one")).hasValueSatisfying(
                found -> assertThat(found.getTicketReference()).isEqualTo("FT-AAAA2222"));
        assertThat(claims.countByTicketTypeId(3L)).isEqualTo(1);
    }

    @Test
    void databaseRefusesASecondClaimWithTheSameKey() {
        claims.saveAndFlush(claim("FT-AAAA2222", "key-one"));

        assertThatThrownBy(() -> claims.saveAndFlush(claim("FT-BBBB3333", "key-one")))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(claims.count()).isEqualTo(1);
        assertThat(claims.existsByTicketReference("FT-BBBB3333")).isFalse();
    }

    @Test
    void databaseRefusesADuplicateTicketReference() {
        claims.saveAndFlush(claim("FT-AAAA2222", "key-one"));

        assertThatThrownBy(() -> claims.saveAndFlush(claim("FT-AAAA2222", "key-two")))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(claims.count()).isEqualTo(1);
        assertThat(claims.findByIdempotencyKey("key-two")).isEmpty();
    }

    @Test
    void aClaimOutlivesItsEventAndTicketType() {
        Claim saved = claims.saveAndFlush(claim("FT-AAAA2222", "key-one"));

        events.deleteById(2L); // also removes the event's ticket types

        assertThat(claims.findById(saved.getId())).hasValueSatisfying(
                kept -> assertThat(kept.getTicketTypeName()).isEqualTo("Conference pass"));
    }

    private static Claim claim(String reference, String key) {
        return new Claim(reference, key, ClaimStatus.ISSUED, 2L, "Tech in Kumasi", 3L, "Conference pass",
                new BigDecimal("300.00"), "Ama Mensah", "ama@example.com", Instant.now());
    }
}
