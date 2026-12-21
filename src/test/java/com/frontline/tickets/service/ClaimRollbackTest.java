package com.frontline.tickets.service;

import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.exception.IdempotencyKeyReusedException;
import com.frontline.tickets.model.Claim;
import com.frontline.tickets.model.ClaimStatus;
import com.frontline.tickets.model.IdempotencyKey;
import com.frontline.tickets.repository.ClaimRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;

// Forces the rare race the unique constraint exists for: a competing request with the same key
// commits its claim just after this request looked the key up. This request's INSERT is then
// rejected by the database, its transaction is rolled back, and it is answered from the claim
// that won. Nothing of the losing attempt may remain.
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ClaimRollbackTest {

    private static final String KEY = "colliding-key";

    @MockitoSpyBean
    private ClaimRepository claims;

    @Autowired
    private ClaimService service;

    private Claim winner;

    @BeforeEach
    void aCompetingRequestHasAlreadyCommitted() {
        winner = claims.saveAndFlush(new Claim("FT-WAAAAAAA", KEY, ClaimStatus.ISSUED, 2L, "Tech in Kumasi", 3L,
                "Conference pass", new BigDecimal("300.00"), "Ama Mensah", "ama@example.com", Instant.now()));
        // ...but both of this request's lookups ran just before that commit, so they found nothing.
        // The third lookup is the recovery after the database rejects the INSERT; it finds the winner.
        doReturn(Optional.empty(), Optional.empty(), Optional.of(winner))
                .when(claims).findByIdempotencyKey(KEY);
    }

    @Test
    void theLosingTransactionIsRolledBackAndAnsweredFromTheWinner() {
        ClaimOutcome outcome = service.claim(2L, 3L, new IdempotencyKey(KEY), new ClaimRequest("Ama Mensah", "ama@example.com"));

        assertThat(outcome.replayed()).isTrue();
        assertThat(outcome.claim().id()).isEqualTo(winner.getId());
        assertThat(claims.count()).isEqualTo(1);
        assertThat(claims.countByTicketTypeId(3L)).isEqualTo(1);
    }

    @Test
    void aLosingRequestWithDifferentDetailsIsRefusedAndLeavesNothingBehind() {
        assertThatThrownBy(() -> service.claim(2L, 3L, new IdempotencyKey(KEY),
                new ClaimRequest("Kofi Boateng", "kofi@example.com")))
                .isInstanceOf(IdempotencyKeyReusedException.class);

        assertThat(claims.count()).isEqualTo(1);
        assertThat(claims.countByTicketTypeId(3L)).isEqualTo(1);
    }
}
