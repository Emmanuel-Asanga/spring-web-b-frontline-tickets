# Design Rationale — Claim a Ticket

Why the claim feature is built the way it is. The contract itself is in [API-DESIGN.md](API-DESIGN.md); the evidence is in [TESTING.md](TESTING.md).

## 1. Retry safety: why an `Idempotency-Key` header

**The problem.** A buyer's browser retries a slow request. The server may already have issued the ticket and only the response was lost, so the retry must not issue a second one.

**Why the client supplies a key.** The server cannot tell a retry from a genuine second purchase by looking at the body: the same buyer may want two tickets. Only the client knows "this is the same attempt", so it generates a key (a UUID) and sends it again when it retries. This follows the IETF HTTPAPI draft *The Idempotency-Key HTTP Header Field* (work in progress). Alternatives considered:

- *Deduplicate on buyer + ticket type:* would wrongly block a buyer's second, intended ticket.
- *Client-chosen claim id with `PUT`:* also idempotent, but it gives clients control of server identifiers and still needs every rule below.

**What a retry gets.** The original result: `201`, the same body and `Location`, plus `Idempotent-Replayed: true`. The client that lost the first response receives exactly the response it missed; the header tells it (and the tests) that nothing new was created.

**The key is checked first.** If stock were checked first, a buyer whose response was lost could retry after the last ticket sold and be told "sold out" while holding a ticket. The same applies to the sales-close rule (section 6) and to a ticket type deleted since.

**Same key, different details → `409`.** The key is already bound to another purchase, so the request conflicts with stored state, and the brief asks for conflicts to return 409. The IETF draft suggests 422 for this case; that was the first design (decision A5), changed with the mentor so that every conflict uses the code the brief specifies. The cost: 409 now covers three situations (sold out, event started, key reused), so a client tells them apart by the `message`, not by the status code. Comparison uses event, ticket type, buyer name and email; email is compared case-insensitively because `Ama@Example.com` reaches the same buyer.

**Refused requests are not recorded.** A 400, 404 or 409 stores nothing, so the client may correct the problem and resend with the same key. Nothing was issued, so nothing can be duplicated.

## 2. Concurrency: no overselling, no duplicates

Retry safety and concurrency solve different problems: the key stops *the same request* being processed twice; locking stops *different buyers* taking more tickets than exist.

- **One transaction per claim.** The claim either completes fully or leaves nothing behind.
- **Row lock on the ticket type** (`@Lock(PESSIMISTIC_WRITE)`, which Hibernate sends to PostgreSQL as `SELECT … FOR NO KEY UPDATE`). Claims for the same ticket type run one after another, so "tickets left?" and "issue one" cannot interleave. Claims for different ticket types do not wait for each other. A pessimistic lock was chosen over optimistic retry because contention is the normal case at a sell-out, exactly when retries would pile up.
- **Key looked up twice.** Once at the start (fast replay), again after the lock: a copy of the request for the same ticket type may have committed while this one waited.
- **Unique constraint on the key: the final guard.** Two copies aimed at *different* ticket types lock different rows and can reach the INSERT together. The database accepts one; the other's transaction is rolled back and it is answered from the winner (replay, or 409 if its details differ).
- **Stock is counted from the claims**, not kept in a counter on `ticket_type`: there is no second number that could drift, and the existing `PUT`, which rewrites the ticket type, cannot reset it.

## 3. Status codes

| Code | When | Why this code |
|---|---|---|
| 201 + `Location` | Claim issued, or replayed | A resource was created; `Location` points at `GET /api/claims/{id}`. |
| 400 + field detail | Invalid buyer details, missing/blank/oversized key, malformed JSON, non-numeric id | The request itself is wrong; `fields` names each problem, as the existing API already does. |
| 404 | Unknown event, unknown ticket type, ticket type of another event, unknown claim | The target does not exist; same rules and messages as the existing endpoints, by reusing their services. |
| 409 | Sold out; event already started; key reused with different details | The request conflicts with the current state: no tickets left, sales closed, or the key already bound to another purchase (section 1). The `message` says which. |

`GET /api/claims/{id}` is top-level rather than nested under the event: a claim must stay readable after its event or ticket type is deleted.

## 4. Absorbing tiered categories without a rewrite

The existing `TicketType` already is a tier: it belongs to one event and has its own **name, price and capacity**. Standard and VIP are created with the existing `POST /api/events/{id}/ticket-types`. Claims, locking and stock are all per ticket type, and each claim records the price paid. So adding tiers needs no change to the claim API, schema or service. If a later rule needs a whole-event limit across tiers, it fits the same pattern: lock the event row instead of (or before) the ticket type row.

## 5. Storage and data model

**PostgreSQL.** The design first kept data in memory like the starter, but "history is never lost" means surviving restarts, so storage moved to PostgreSQL with the mentor's agreement (design note A1). All data moved, not just claims: durable claims pointing at non-durable events would be inconsistent. Flyway creates the schema and loads the starter data once; Hibernate only validates. The password comes from `DB_PASSWORD` or a Git-ignored `.env`.

**Existing endpoints unchanged.** Entities keep their constructors and getters, and the repositories keep the method names the services call, so `EventService` and `TicketTypeService` are untouched. Columns have no new length or precision limits, the starter data keeps ids 1–2 and 1–3, and the 12 original tests pass unmodified.

**Normalization.** `event` and `ticket_type` are in third normal form, with no stored derived values (tickets sold is counted, not stored). `claim` is an append-only historical record: the copied event name, ticket type name and price are facts *at the time of purchase* ("price at the time of order"), so they are not a 3NF violation. The one deliberate denormalization is `claim.event_id`, which is also reachable through the ticket type. It is kept because claims have no foreign keys (they must outlive deletes); without it, a claim whose ticket type was deleted would lose its event. Claims are never edited, so the copy cannot go stale. Rejected alternatives: dropping the column breaks the API contract; never physically deleting events and ticket types ("soft delete") would rewrite the internals of the existing endpoints.

## 6. Improvement beyond the brief: sales close when the event starts

**Value.** Without it, the API would sell tickets for events that have begun or ended (Highlife Night, 19 December 2026, is one), leading to refunds, disputes and reputational damage: exactly what the founder wants to avoid.

**Decisions.** Claims are refused with 409 from the start time onwards; the exact start time is refused. Event times are stored without a zone and mean local time at the venue, so "now" is read in `Africa/Accra` (setting `frontline.time-zone`). The check runs after the key lookups, so a purchase made before the start is still returned to its retry. Time comes from an injected `Clock`, which lets tests set the exact moment and keeps them from failing once a seeded event's real date passes.

## 7. Error handling scope

New error types (409 sold out, 409 sales closed, 409 key reused, 400 invalid key) are handled globally; only new code throws them, so existing endpoints are unaffected. Malformed JSON and non-numeric ids get the standard `ApiError` shape **on the claim endpoints only** (design note A6): the existing endpoints keep the responses the website already receives.

## 8. Known limitations

- **No authentication.** Anyone can claim, and because claim ids are sequential (1, 2, 3…), anyone can read every claim, including buyers' names and emails. Real use needs authentication (and unguessable public ids); it was out of scope.
- **No payment.** A claim issues a ticket directly; payment, holds, refunds and cancellation are out of scope (`status` allows a future state without changing the record).
- **Idempotency keys never expire.** Fine at this scale; a production system would expire old keys.
- **Existing `PUT`/`DELETE` and claims.** By PostgreSQL's row-locking rules, an update or delete of a ticket type waits while a claim holds that row's `FOR NO KEY UPDATE` lock; this is not covered by a dedicated test.
- **Connections held while waiting for a lock.** A claim waiting for a ticket type's row lock keeps its database connection. The pool holds 10 connections (the default), so in a sell-out with more than 10 simultaneous buyers for one ticket type, further requests wait for a free connection and fail if none frees up within 30 seconds (the pool's default timeout). This follows from the configuration; it was not load-tested. 40 simultaneous requests completed normally because each claim is short; a busy production sell-out would need a larger pool, a lock timeout, or a queue in front of the claim endpoint.
- **OpenAPI of the original endpoints.** The starter's generated description listed `POST` as returning 200 and no error responses. It is now annotated with the real responses (201 with `Location`, 204, 400, 404), without changing any behaviour; a test keeps it accurate.
