package com.frontline.tickets.service;

import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.exception.IdempotencyKeyReusedException;
import com.frontline.tickets.exception.SoldOutException;
import com.frontline.tickets.model.IdempotencyKey;
import com.frontline.tickets.repository.ClaimRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// Many threads released at the same instant against the real service and a real PostgreSQL database.
// Seed data: ticket type 3 ("Conference pass", event 2) has a capacity of 5.
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ClaimConcurrencyTest {

    private static final long EVENT_ID = 2L;
    private static final long TICKET_TYPE_ID = 3L;
    private static final int CAPACITY = 5;

    @Autowired
    private ClaimService service;

    @Autowired
    private ClaimRepository repository;

    @Test
    void buyersRacingForTheLastTicketsNeverOversell() throws Exception {
        int buyers = 40;
        List<Callable<ClaimOutcome>> attempts = new ArrayList<>();
        for (int i = 0; i < buyers; i++) {
            int buyer = i;
            attempts.add(() -> service.claim(EVENT_ID, TICKET_TYPE_ID, new IdempotencyKey("race-buyer-" + buyer),
                    new ClaimRequest("Buyer " + buyer, "buyer" + buyer + "@example.com")));
        }

        List<Future<ClaimOutcome>> results = runAllAtOnce(attempts);

        int issued = 0;
        int soldOut = 0;
        for (Future<ClaimOutcome> result : results) {
            try {
                result.get();
                issued++;
            } catch (java.util.concurrent.ExecutionException e) {
                assertThat(e.getCause()).isInstanceOf(SoldOutException.class);
                soldOut++;
            }
        }
        assertThat(issued).isEqualTo(CAPACITY);
        assertThat(soldOut).isEqualTo(buyers - CAPACITY);
        assertThat(repository.countByTicketTypeId(TICKET_TYPE_ID)).isEqualTo(CAPACITY);
        assertThat(repository.count()).isEqualTo(CAPACITY);
    }

    @Test
    void identicalRequestsArrivingTogetherCreateOneClaim() throws Exception {
        int copies = 20;
        IdempotencyKey key = new IdempotencyKey("same-attempt-sent-twenty-times");
        ClaimRequest request = new ClaimRequest("Ama Mensah", "ama@example.com");
        List<Callable<ClaimOutcome>> attempts = new ArrayList<>();
        for (int i = 0; i < copies; i++) {
            attempts.add(() -> service.claim(EVENT_ID, TICKET_TYPE_ID, key, request));
        }

        List<Future<ClaimOutcome>> results = runAllAtOnce(attempts);

        int created = 0;
        int replayed = 0;
        Long claimId = null;
        for (Future<ClaimOutcome> result : results) {
            ClaimOutcome outcome = result.get();
            if (outcome.replayed()) {
                replayed++;
            } else {
                created++;
            }
            if (claimId == null) {
                claimId = outcome.claim().id();
            }
            assertThat(outcome.claim().id()).isEqualTo(claimId);
        }
        assertThat(created).isEqualTo(1);
        assertThat(replayed).isEqualTo(copies - 1);
        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.countByTicketTypeId(TICKET_TYPE_ID)).isEqualTo(1);
    }

    @Test
    void oneKeySentToTwoTicketTypesAtOnceStillCreatesOneClaim() throws Exception {
        // Requests for different ticket types lock different rows, so they can reach the INSERT
        // together; only the unique constraint on the key stops a second claim.
        int copies = 20;
        IdempotencyKey key = new IdempotencyKey("one-key-two-ticket-types");
        ClaimRequest request = new ClaimRequest("Ama Mensah", "ama@example.com");
        List<Callable<ClaimOutcome>> attempts = new ArrayList<>();
        for (int i = 0; i < copies; i++) {
            boolean conference = i % 2 == 0;
            attempts.add(() -> service.claim(conference ? EVENT_ID : 1L, conference ? TICKET_TYPE_ID : 1L, key, request));
        }

        List<Future<ClaimOutcome>> results = runAllAtOnce(attempts);

        int created = 0;
        int replayed = 0;
        int refused = 0;
        for (Future<ClaimOutcome> result : results) {
            try {
                ClaimOutcome outcome = result.get();
                if (outcome.replayed()) {
                    replayed++;
                } else {
                    created++;
                }
            } catch (java.util.concurrent.ExecutionException e) {
                assertThat(e.getCause()).isInstanceOf(IdempotencyKeyReusedException.class);
                refused++;
            }
        }
        assertThat(created).isEqualTo(1);
        assertThat(created + replayed + refused).isEqualTo(copies);
        assertThat(repository.count()).isEqualTo(1);
    }

    /** Starts every task on its own thread and releases them together, to maximise overlap. */
    private static <T> List<Future<T>> runAllAtOnce(List<Callable<T>> tasks) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return task.call();
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (Future<T> future : futures) {
                try {
                    future.get(10, TimeUnit.SECONDS);
                } catch (Exception ignored) {
                    // Outcomes, including expected exceptions, are inspected by the caller.
                }
            }
            return futures;
        } finally {
            pool.shutdownNow();
        }
    }
}
