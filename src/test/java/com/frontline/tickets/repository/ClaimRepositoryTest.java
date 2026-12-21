package com.frontline.tickets.repository;

import com.frontline.tickets.model.Claim;
import com.frontline.tickets.model.ClaimFingerprint;
import com.frontline.tickets.model.ClaimStatus;
import com.frontline.tickets.model.IdempotencyKey;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The repository plays the role a database unique constraint would: a key or ticket reference
// can be recorded once, and a refused save leaves no trace.
class ClaimRepositoryTest {

    private final ClaimRepository repository = new ClaimRepository();

    @Test
    void storesAClaimWithItsKeyAndCountsItAgainstTheTicketType() {
        Claim saved = repository.save(claim("FT-AAAA1111"), new IdempotencyKey("key-one"), fingerprint());

        assertThat(saved.getId()).isEqualTo(1L);
        assertThat(repository.findById(1L)).contains(saved);
        assertThat(repository.findByIdempotencyKey(new IdempotencyKey("key-one")))
                .hasValueSatisfying(record -> assertThat(record.claimId()).isEqualTo(1L));
        assertThat(repository.countIssuedByTicketTypeId(3L)).isEqualTo(1);
    }

    @Test
    void refusesASecondClaimForTheSameKeyAndStoresNothing() {
        repository.save(claim("FT-AAAA1111"), new IdempotencyKey("key-one"), fingerprint());

        assertThatThrownBy(() -> repository.save(claim("FT-BBBB2222"), new IdempotencyKey("key-one"), fingerprint()))
                .isInstanceOf(IllegalStateException.class);

        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.countIssuedByTicketTypeId(3L)).isEqualTo(1);
        assertThat(repository.existsByTicketReference("FT-BBBB2222")).isFalse();
    }

    @Test
    void refusesADuplicateTicketReferenceAndStoresNothing() {
        repository.save(claim("FT-AAAA1111"), new IdempotencyKey("key-one"), fingerprint());

        assertThatThrownBy(() -> repository.save(claim("FT-AAAA1111"), new IdempotencyKey("key-two"), fingerprint()))
                .isInstanceOf(IllegalStateException.class);

        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.findByIdempotencyKey(new IdempotencyKey("key-two"))).isEmpty();
    }

    private static Claim claim(String reference) {
        return new Claim(null, reference, ClaimStatus.ISSUED, 2L, "Tech in Kumasi", 3L, "Conference pass",
                new BigDecimal("300.00"), "Ama Mensah", "ama@example.com", Instant.now());
    }

    private static ClaimFingerprint fingerprint() {
        return ClaimFingerprint.of(2L, 3L, "Ama Mensah", "ama@example.com");
    }
}
