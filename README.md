# Ledger Microservices System

A two-service system for recording financial transaction events against per-account ledgers.
Upstream feeds aren't perfectly synchronized: the same event can be delivered more than once, and
events can arrive out of chronological order. This system stays correct under both, and degrades
predictably rather than falling over when one service can't reach the other.

Both services are built around a **hexagonal (ports and adapters)** architecture: the domain model
and use cases have no framework dependencies at all — no Spring annotations, no JPA, no HTTP.
Everything that talks to the outside world (REST controllers, JPA repositories, the outbound HTTP
client) is an adapter plugged in from the edges through a port interface.

## Architecture

```
Client ──HTTP──▶ ingestion-service (:9090) ──HTTP + bulkhead/timeout──▶ ledger-core-service (:9091)
                        │                                                        │
                    H2 (ingestiondb)                                     H2 (ledgercoredb)
```

- **ingestion-service** is the only service a client talks to. It validates incoming events,
  guarantees idempotency, durably records every event it receives, and forwards confirmed
  transactions to ledger-core-service. It keeps its own database and has no idea ledger-core-service
  uses JPA, H2, or anything else on the other side of the `LedgerGateway` port.
- **ledger-core-service** owns account balances and posting history. It's never called by anything
  except ingestion-service and keeps its own separate database.
- Communication is synchronous REST. A trace ID generated at ingestion-service for each incoming
  request is propagated to ledger-core-service over HTTP headers (Spring's Brave-based tracing),
  so one client call can be followed through both services' logs.

### Endpoints

**ingestion-service**

| Method | Endpoint | Notes |
|---|---|---|
| `POST` | `/events` | Submit a transaction event. Idempotent on `eventId`. |
| `GET` | `/events/{eventId}` | Fetch a single event. Works even if ledger-core-service is down. |
| `GET` | `/events?account={accountId}` | Events for an account, chronological by `eventTimestamp`. |
| `GET` | `/accounts/{accountId}/balance` | Proxies ledger-core-service's balance. |
| `GET` | `/health` | Health check, includes DB connectivity and bulkhead state. |

The balance endpoint isn't a strict requirement of ingestion-service's own responsibilities, but
since ledger-core-service is internal-only, a client has no other way to read a balance — so
ingestion-service has to expose it, with the same "clear error when the ledger is unreachable"
behavior as everything else. See `LedgerBalanceProxyController`.

**ledger-core-service** (internal)

| Method | Endpoint | Notes |
|---|---|---|
| `POST` | `/accounts/{accountId}/transactions` | Post a movement. Idempotent on `externalEventId`. |
| `GET` | `/accounts/{accountId}/balance` | Current balance. |
| `GET` | `/accounts/{accountId}` | Balance plus recent posting history. |
| `GET` | `/health` | Health check. |

## Design notes

**Hexagonal structure.** Each service has `domain` (entities + use-case ports, zero framework
imports), `application` (use-case implementations, orchestration only), and `adapter/in` /
`adapter/out` (the actual Spring/JPA/HTTP code). The domain layer could be unit-tested with no
Spring context at all — nothing in it depends on the framework.

**Idempotency.** Both services dedupe on the event's external ID via a unique database constraint.
The happy path checks for an existing record first; a unique-constraint violation from a lost race
against a concurrent identical submission is caught and translated into a domain-level exception
(`DuplicateEntryException` / `DuplicateEventRaceException`) rather than leaking a JPA exception
across the port boundary, so the application layer never has to know persistence is involved.

**Out-of-order tolerance.** A ledger's balance is `sum(CREDIT) − sum(DEBIT)`, which is commutative:
the order movements are *applied* in doesn't change the final balance. Order only matters for
*display* — event and posting listings are always sorted by `occurredAt`/`eventTimestamp`, not by
arrival order.

**Retrying an unresolved event.** If ledger-core-service was unreachable when an event first came
in, ingestion-service still keeps the record (status `UNRESOLVED`) instead of dropping it. If the
same `eventId` is resubmitted, ingestion-service retries the forward using the *originally stored*
event — not whatever the retry payload happens to contain — so a retry can only ever resolve to the
same transaction it was always going to be. Once a record reaches `CONFIRMED`, further submissions
of that `eventId` are pure idempotent replays and never call ledger-core-service again.

**Resiliency: bulkhead + timeout.** ingestion-service isolates its call to ledger-core-service
behind a Resilience4j `ThreadPoolBulkhead` with a `TimeLimiter` on top, rather than a circuit
breaker. The call runs on its own small, bounded thread pool — if ledger-core-service turns slow or
unresponsive, those requests pile up in the bulkhead's own queue instead of consuming
ingestion-service's regular request-handling threads, and the time limiter guarantees no single
call can hold a request open past its configured timeout. Given the two failure modes an
unavailable downstream actually produces — occupied threads and open-ended waits — a bulkhead deals
with the former directly and a timeout deals with the latter directly, without needing to model
failure rates or track state transitions the way a circuit breaker does.

One consequence worth calling out: because the outbound call executes on the bulkhead's own worker
thread rather than the original request thread, the active trace context doesn't cross that thread
boundary automatically (it lives in a `ThreadLocal` tied to the *original* thread). That's handled
by capturing a Micrometer `ContextSnapshot` before dispatching to the bulkhead and restoring it
inside the async task — see `LedgerHttpCaller`.

**Graceful degradation.** When ledger-core-service is down: `POST /events` returns `503` (not a
hang, not a `500`); `GET /events/{eventId}` and `GET /events?account=` keep working since they only
touch ingestion-service's own database; balance queries return `503` with a clear message.

**Tracing.** Spring Boot's Micrometer Tracing + Brave integration — a trace ID is generated per
incoming request, propagated to ledger-core-service over HTTP headers, and injected into every log
line via MDC, with no manual header-plumbing code required.

**Structured logging.** Both services emit JSON to stdout (`logstash-logback-encoder`) with
timestamp, level, logger, service name, and `traceId`/`spanId` whenever a trace is active.

**Metrics.** Beyond Actuator's built-in `http.server.requests` timer, each service records
explicit counters: ledger-core-service tracks `ledger.entries.posted` (tagged CREDIT/DEBIT) and
`ledger.entries.duplicate`; ingestion-service tracks `intake.events.received`,
`intake.events.confirmed`, `intake.events.duplicate`, and `intake.events.unresolved`. Both are
visible at `/metrics` and `/prometheus`.

## Prerequisites

- Java 21+
- Docker + Docker Compose, or nothing else — a Maven wrapper is checked in.

## Running with Docker Compose

```
docker compose up --build
```

Builds and starts both services, ingestion-service on `:9090` and ledger-core-service on `:9091`,
with ingestion-service waiting on ledger-core-service's health check before it starts.

Verified end-to-end against real containers: both reach `healthy`; idempotent submission,
out-of-order balance correctness, and the balance proxy all behave correctly over the real Docker
network; stopping the `ledger-core-service` container makes ingestion-service return `503` on
`POST /events` and the balance proxy while `GET /events/{eventId}` keeps working — then everything
recovers once `ledger-core-service` is started again.

## Running manually

```
./mvnw -pl ledger-core-service spring-boot:run
```

In a second terminal:

```
./mvnw -pl ingestion-service spring-boot:run
```

(`mvnw.cmd` on Windows.) ledger-core-service must be reachable at `ledger-client.base-url`
(`ingestion-service/src/main/resources/application.yml`, defaults to `http://localhost:9091`), or
override it via the `LEDGER_CLIENT_BASE_URL` environment variable.

Or build both jars once and run them directly:

```
./mvnw -q package -DskipTests
java -jar ledger-core-service/target/ledger-core-service-*-exec.jar
java -jar ingestion-service/target/ingestion-service-*.jar
```

## Running the tests

```
./mvnw test
```

21 tests across both modules:

- **ledger-core-service** — idempotency, out-of-order balance correctness, validation, 404s.
- **ingestion-service** — idempotency, validation, chronological listing, a resiliency suite
  covering both a failing and a slow downstream (verifying the timeout actually bounds the wait,
  not just that failures are handled), trace propagation, and a full
  ingestion-service-to-real-ledger-core-service integration test with no mocking on either side.

## Example requests

Submit a new event:

```
curl -i -X POST http://localhost:9090/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-001",
    "accountId": "acct-123",
    "type": "CREDIT",
    "amount": 150.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:02:11Z"
  }'
```

```
HTTP/1.1 201 Created

{
  "eventId": "evt-001",
  "accountId": "acct-123",
  "type": "CREDIT",
  "amount": 150.00,
  "currency": "USD",
  "eventTimestamp": "2026-05-15T14:02:11Z",
  "metadata": null,
  "status": "CONFIRMED",
  "receivedAt": "2026-07-17T02:33:40.607Z",
  "settledAt": "2026-07-17T02:33:41.074Z",
  "unresolvedReason": null,
  "duplicate": false
}
```

Resubmitting the same `eventId` returns `200` instead of `201`, with `duplicate: true` and no
balance change. Stopping ledger-core-service and retrying `POST /events` returns:

```
HTTP/1.1 503 Service Unavailable

{
  "timestamp": "2026-07-17T02:34:12.664Z",
  "status": 503,
  "error": "Service Unavailable",
  "message": "ledger-core-service is unreachable",
  "path": "/events"
}
```
