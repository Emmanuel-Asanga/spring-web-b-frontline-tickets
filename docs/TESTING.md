# Testing

## How to run

Tests run against a real PostgreSQL. They use a separate database, `frontline_tickets_test`, which is wiped and rebuilt from the Flyway migrations for every Spring test context, so they never touch application data. Set up the database as in the [README](../README.md), then:

```bash
mvn test
```

**Never point `TEST_DB_URL` at a database whose data you need:** the tests wipe the test database on every run.

Tests also run in CI (GitHub Actions) on every push and pull request to `main`, against a PostgreSQL service container.

All tests run on a test clock fixed at **1 December 2026, 12:00 Accra time** (before both seeded events), so results do not depend on the real date. Individual tests move it when time matters.

## What is covered

51 tests, all passing on PostgreSQL 18 (development machine) and PostgreSQL 16 (CI).

| Class | Tests | What it proves |
|---|---|---|
| `EventApiTest` | 5 | The original event endpoints. **Unchanged from the starter.** |
| `TicketTypeApiTest` | 7 | The original ticket type endpoints. **Unchanged from the starter.** |
| `ClaimApiTest` | 21 | The claim contract end to end: successful claim and its `Location`; reading a claim; **retry returns the original claim**; **the replayed and read-back bodies are identical to the first, character for character, even when the clock has nanoseconds**; **retries do not use up tickets**; email case ignored for retries; **retry after sell-out still returns the original ticket**; same key with different details → 409; refused requests do not use up the key; sold out → 409; unknown event, ticket type, another event's ticket type and unknown claim → 404; invalid buyer details, missing/blank/oversized key, malformed JSON and non-numeric id → 400 with the standard error shape; a claim keeps what was bought after its ticket type is edited and deleted; lowering capacity below tickets issued keeps them and refuses new claims; existing endpoints keep their own malformed-body response. |
| `ClaimSalesWindowTest` | 6 | Improvement: sold one second before the start; **refused at the exact start time**; refused after the start with nothing stored; a retry after the start returns the ticket bought before; other events still sell; claim time comes from the application clock. |
| `ClaimConcurrencyTest` | 3 | Threads released at the same instant against the real database: **40 buyers for 5 tickets → exactly 5 issued**; 20 identical requests → 1 claim and 19 replays; one key sent to two ticket types at once → 1 claim. |
| `ClaimRollbackTest` | 2 | Forces the race the unique constraint exists for: the losing transaction is **rolled back, leaves nothing behind**, and is answered from the winner (replay, or 409 if its details differ). |
| `ClaimRepositoryTest` | 4 | Database guarantees on their own: the key and the ticket reference are each unique; a claim outlives its event and ticket type. |
| `ClaimOpenApiTest` | 1 | The generated OpenAPI documents the required key header, both response headers, and 400/404/409 with the `ApiError` schema, including that a reused key is a 409. |
| `ExistingEndpointsOpenApiTest` | 2 | The generated OpenAPI of the original endpoints matches their real responses: 201 with `Location` (not 200) for creates, 204 for deletes, and 400/404 with the `ApiError` schema. |

## Do the tests prove anything?

During development the key protections were removed on purpose and the tests were run again. Each change was then reverted. These checks are not part of the build.

| Change made on purpose | Result |
|---|---|
| Ticket type read without the row lock | Race test failed: **10, then 11 tickets sold** against a capacity of 5 |
| Unique constraint on the idempotency key removed | 3 tests failed (`ClaimRepositoryTest`, both `ClaimRollbackTest` tests) |
| Stock checked before the idempotency key | `retryAfterSellOutStillReturnsTheOriginalTicket` failed: 409 instead of the original 201 |
| Sales-close check removed | 2 `ClaimSalesWindowTest` tests failed |
| Sales closed only *after* the start time (off by one) | `refusesAClaimAtTheExactStartTime` failed |
| *A real defect, found in an external review:* the claim time was saved with nanoseconds, while PostgreSQL stores microseconds | `aRetryReturnsExactlyTheSameBodyEvenWhenTheClockHasNanoseconds` failed on that code (first response `…00.123456789Z`, replay `…00.123457Z`); fixed by recording the time to the microsecond |

### End-to-end check of the running application (21 December 2026)

The application was started on its own (outside the test framework) against an empty PostgreSQL database with the real clock and called over HTTP, inspecting the database after each step: a claim returned 201 with its `Location`; a retry returned the same claim with `Idempotent-Replayed: true` and left exactly one row; the same key with another buyer was refused (422 at the time; now 409, see A5); a new key created a second claim; invalid input, unknown resources and a started event returned 400, 404 and 409. **40 simultaneous requests for the last 3 tickets produced exactly 3 claims** (37 × 409, 5 of 5 issued, no duplicate keys), and **20 simultaneous copies of one request produced one claim** and 19 replays. A VIP ticket type created through the existing endpoint could be claimed at its own price, and claims kept their event name, ticket type name and price after the ticket type and event were edited and deleted.

Restart survival was checked by hand once: a claim was made, the application fully stopped and started again, and the claim was still returned; retrying it returned `Idempotent-Replayed: true`, and the starter data was not loaded twice.

## What is not covered

- **Concurrency tests are probabilistic.** They release many threads at once and assert the invariants, but cannot force every interleaving. The one rare race that matters most (two copies reaching the INSERT together) is therefore also forced deterministically in `ClaimRollbackTest`.
- **Time zone.** Accra is UTC+0, so the tests cannot tell "Accra time" apart from UTC; a wrong zone setting would not be detected.
- **Existing `PUT`/`DELETE` racing a claim** on the same ticket type: relies on PostgreSQL row locking, no dedicated test.
- **Restart survival and the HTTP-level checks are not automated**; they were checked manually as described above.
- **No load or performance testing**, and no test of behaviour when the database is unavailable.
- **API tests use MockMvc** inside the application; REST Assured is on the classpath from the starter but unused, and no Postman collection is included.
