# Frontline Tickets: Events API

Starter repository for the **Spring Web Fundamentals** applied lab. Read the lab
brief alongside this repository; it explains the business, what you must deliver,
and how your work is assessed.

## What this is

The Spring Boot API (Spring Boot 4.1, JDK 21) that Frontline Tickets' website uses to list
events and the ticket types on sale, extended with a retry-safe claim-a-ticket feature: controller,
service and repository layers, request and response DTOs with validation, and a global error
handler. Data is stored in PostgreSQL, so it survives restarts; the schema and starter data are
created by Flyway migrations in `src/main/resources/db/migration`.

## Running it

Needs JDK 21, Maven and PostgreSQL (developed on 18, tested in CI on 16).

**1. A database.** Either with Docker:

```bash
cp .env.example .env     # then set your own DB_PASSWORD in .env (never commit .env)
docker compose up -d     # PostgreSQL with the app database and the test database
```

or with a locally installed PostgreSQL, once, as the `postgres` admin user (`psql -U postgres -h localhost`):

```sql
CREATE ROLE frontline LOGIN PASSWORD 'choose-a-password';
CREATE DATABASE frontline_tickets OWNER frontline;
CREATE DATABASE frontline_tickets_test OWNER frontline;
```

then copy `.env.example` to `.env` and set `DB_PASSWORD` to that password.

**2. Run it.**

```bash
mvn spring-boot:run      # starts the API on http://localhost:8080
mvn test                 # runs all tests against the test database
```

The database password is read from `.env` or from the `DB_PASSWORD` environment variable; it is
never stored in a tracked file. Tests use a separate database (`frontline_tickets_test`), which is
wiped and rebuilt from the migrations for each test context, so they never touch your data.

The API description is at `http://localhost:8080/swagger-ui.html`.

## The endpoints today

| Method | Path | What it does |
| --- | --- | --- |
| GET | `/api/events` | List the events |
| GET | `/api/events/{id}` | Fetch one event |
| POST | `/api/events` | Add an event |
| PUT | `/api/events/{id}` | Change an event |
| DELETE | `/api/events/{id}` | Remove an event |
| GET | `/api/events/{eventId}/ticket-types` | List an event's ticket types |
| GET | `/api/events/{eventId}/ticket-types/{id}` | Fetch one ticket type |
| POST | `/api/events/{eventId}/ticket-types` | Add a ticket type |
| PUT | `/api/events/{eventId}/ticket-types/{id}` | Change a ticket type |
| DELETE | `/api/events/{eventId}/ticket-types/{id}` | Remove a ticket type |
| POST | `/api/events/{eventId}/ticket-types/{ticketTypeId}/claims` | Claim one ticket (requires an `Idempotency-Key` header; retry-safe) |
| GET | `/api/claims/{claimId}` | Read a claim |

The website depends on the first ten endpoints; they behave exactly as before, and their
original tests still pass unchanged. The claim endpoints are designed in `docs/API-DESIGN.md`.

## Documentation

- [docs/API-DESIGN.md](docs/API-DESIGN.md): the reviewed API design for claiming a ticket
- [docs/DESIGN-RATIONALE.md](docs/DESIGN-RATIONALE.md): why it is built this way, and known limitations
- [docs/TESTING.md](docs/TESTING.md): how to run the tests, what they cover and what they do not

## What to hand in

See the lab brief. You will talk through your work in a live review.
