# Selassie's Table: Reservations API

The Spring Boot API behind Selassie's Table's booking app, with a new **reserve-a-table**
feature. Bookings are safe to retry, a taken slot is answered with 409, every booking keeps
its history, and the design leaves room for a waitlist. The existing endpoints keep working.

Built for the **Spring Web Fundamentals** applied lab. The reasoning behind each choice is in
the [design note](docs/design-note.md); this page is the short version.

## Running it

Needs JDK 21 and Maven.

```bash
mvn spring-boot:run      # starts the API on http://localhost:8080
mvn test                 # runs the tests and fails below 100% line or branch coverage
```

- **API description:** `http://localhost:8080/swagger-ui.html` while the app runs. A copy is
  committed in [docs/openapi.json](docs/openapi.json). `ApiSpecTest` fails when it no longer
  matches the code, and writes the current spec to `target/openapi.json` to copy over it.
- **Coverage report:** `target/site/jacoco/index.html` after `mvn test`. What the figure does
  and does not prove is in the [coverage note](docs/coverage-note.md).
- **Data is kept in memory,** as in the starter: a restart clears everything.

## Booking a table

| Method | Path | Success | Errors |
| --- | --- | --- | --- |
| POST | `/api/bookings` | 201 + `Location` | 400, 404, 409, 410, 422 |
| GET | `/api/bookings/{id}` | 200 | 404, 410 once cancelled |
| GET | `/api/bookings?date=YYYY-MM-DD` | 200, confirmed bookings by time | 400 |
| DELETE | `/api/bookings/{id}` | 204, also when repeated | 404 |
| GET | `/api/bookings/{id}/history` | 200, events oldest first | 404 |
| GET | `/api/tables/availability?date=&time=&partySize=` | 200, free tables smallest first | 400 |

A booking needs an `Idempotency-Key` header: a new value per booking attempt (a UUID in the
app; any text up to 255 characters works), resent unchanged on every retry of that attempt.

```bash
KEY=$(uuidgen)                 # one new key per booking attempt
DATE=$(date -d '+7 days' +%F)  # a week from today; on macOS: date -v+7d +%F
curl -i -X POST http://localhost:8080/api/bookings \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: $KEY" \
  -d '{"tableId": 3, "date": "'"$DATE"'", "time": "19:30", "partySize": 3,
       "guestName": "Test Guest", "phone": "0200000000"}'
```

The date must be from today up to 90 days ahead. A date in the past, or further ahead, gets
400 instead of 201.

Sending the same request again with the same `$KEY` returns the **same booking**, still 201, with
`Idempotent-Replayed: true`. No second booking is made.

**Every error has one shape.** `code` is stable for the app to act on; `fields` names each
invalid input and is empty otherwise:

```json
{
  "timestamp": "2026-12-20T12:00:00Z",
  "status": 409,
  "error": "Conflict",
  "code": "SLOT_TAKEN",
  "message": "Table 3 is already booked within 2 hours of 19:30 on 2026-12-24",
  "fields": {}
}
```

| Status | `code` | When |
| --- | --- | --- |
| 400 | `VALIDATION_FAILED` | Missing or bad key, invalid or missing field (named in `fields`), a body that is not JSON, a name over 100 characters, a phone that is not 7 to 15 digits starting with 0 or + and a country code, a party size that is not 1 to 20, a time in the past, a date more than 90 days ahead, a time after the 22:00 last seating |
| 404 | `NOT_FOUND` | No such table, booking or path |
| 405 | `METHOD_NOT_ALLOWED` | The path does not take this verb; `Allow` lists those it does |
| 409 | `SLOT_TAKEN` | The table is booked within two hours of this time |
| 409 | `REQUEST_IN_PROGRESS` | The first request with this key is still running; retry after `Retry-After` seconds |
| 410 | `BOOKING_CANCELLED` | The booking, or the one this key made, was cancelled |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | The body is not sent as `application/json` |
| 422 | `KEY_REUSED` | The key was already used with a different body |
| 422 | `PARTY_TOO_LARGE` | The party does not fit the table |
| 500 | `INTERNAL_ERROR` | A fault on the server; details are logged, not returned |

## The existing endpoints

| Method | Path | What it does |
| --- | --- | --- |
| GET | `/api/tables` | List the tables |
| GET | `/api/tables/{id}` | Fetch one table |
| POST | `/api/tables` | Add a table |
| PUT | `/api/tables/{id}` | Change a table |
| DELETE | `/api/tables/{id}` | Remove a table |
| GET | `/api/reservations` | List reservations (optional `?date=YYYY-MM-DD`) |
| GET | `/api/reservations/{id}` | Fetch one reservation |
| POST | `/api/reservations` | Make a reservation |
| PUT | `/api/reservations/{id}` | Change a reservation |
| DELETE | `/api/reservations/{id}` | Delete a reservation for good; no record of it is kept |

Their successful responses are unchanged, and the starter's tests for them all still pass. The
OpenAPI spec now documents their real statuses too. **Two deliberate changes:**

- A legacy `POST` or `PUT` that would overlap a booking or another reservation on the same
  table now gets **409 `SLOT_TAKEN`**.
- Their errors now use the shared error shape shown above, with a `code` and a `fields` entry for
  each invalid input. This includes a malformed value or a body that is not JSON (400), a
  wrong verb (405) and a wrong media type (415), which keep their status.

The first change matters most: without it, the old routes could still double-book a table
that the new feature had promised to someone. The design note (section 4) explains why
this change was worth making to a route the app depends on.

## Design rationale

The problems were ranked by the harm each does to the restaurant. **A retried request creating
a duplicate booking came first**: it happens in normal use whenever a phone's connection is
slow, nobody can see it, and a clash check alone makes it worse by telling a diner whose
booking worked that the table is taken. [Design note, section 1.](docs/design-note.md)

| Decision | Why |
| --- | --- |
| **A required `Idempotency-Key` on create** | Only the client knows whether two requests are the same attempt. A key that is optional would leave the guarantee open to any app that forgets it. |
| **A retry replays the first outcome as 201** | To the app, a retry should look exactly like a first success. `Idempotent-Replayed` says it was a retry. |
| **The same key with a new body is 422, even after a failure** | A key names one attempt. Accepting a new body under an old key would make a late retry indistinguishable from an edit. |
| **Any failure marks the key `FAILED`, in a `finally` block** | An unexpected error must not leave the key stuck, where every retry would get 409 for ever. The error itself still reaches the caller. |
| **One restaurant-wide lock around clash check and save** | Nothing can be saved between the check and the save, for bookings and legacy writes alike. A few bookings a minute make a single lock cheap, and it is easy to get right. |
| **A fixed 2-hour seating, last start 22:00** | Without a length, 19:00 and 19:15 on one table do not clash, and the 409 means little. Two hours is an assumption for the owner to confirm. |
| **`/api/bookings` as a new resource beside `/api/reservations`** | The new guarantees hold for every booking, and the routes the current app uses stay as they are. |
| **Cancelling is a soft delete** | The booking is kept as `CANCELLED` and a `CANCELLED` event is recorded, so a dispute can be settled from `/history`. Reading it afterwards gives 410, so it is never mistaken for a live booking. |
| **Refused requests are not logged** | A log of refusals was built, then removed: the owner asked for booking history, the guest already gets a clear error, and it kept the phone numbers of people who never became guests. |
| **History behind its own interface** | Moving history to a database replaces one class. |

**Ready for a waitlist without a rewrite.** The waitlist would be its own resource with its own
statuses, so `Booking` keeps meaning a real booking and 409 `SLOT_TAKEN` keeps its contract.
The `CANCELLED` event is where it would hook in to offer a freed table, and accepting an offer
would create an ordinary booking. [Design note, section 6.](docs/design-note.md)

## Improvement beyond the brief: availability lookup

`GET /api/tables/availability?date=2026-12-24&time=19:30&partySize=4` lists the tables free
for that seating and big enough for the party, **smallest first**. A host on the phone sees
every option at once instead of trying tables one 409 at a time, and a couple is steered away
from the six-seat table that a larger party may want later. It uses the same overlap rule as
the clash check, from one shared class. It only reads, so it needs no key and no lock: the list
is a snapshot, and the booking response is what decides. [Design note, section 7.](docs/design-note.md)

## Tests

174 tests, with 100% of lines and branches covered and the build enforcing it. The concurrency
tests send simultaneous requests for 50 rounds. The main safeguards were broken on purpose to
check that the tests catch it. The [coverage note](docs/coverage-note.md) explains what the
number does and does not prove.

## Conventions

- **Packages** are `com.selassies.table`, organised by layer (`controller`, `service`,
  `repository`, `model`, `dto`, `exception`, `web`, `config`). This keeps to the starter. The
  AmaliTech standard's `com.amalitech` prefix was not adopted because renaming every package
  of an existing codebase would only create noise; the project's own convention takes
  precedence where it is consistent. The Maven `groupId` is `com.amalitech.training`, as in
  the starter, so it does not match the package name.
- **Indentation** is four spaces, as in the starter.
- **All code**, starter files included, follows the AmaliTech Java standard.

## Known gaps

Single instance only; the legacy routes still lose history and skip the new rules; deleting a
table can strand its bookings; no authentication; idempotency keys are never expired. Each is
explained in the [design note, section 9](docs/design-note.md).

**Run it on localhost only.** No route checks who is calling, and bookings hold guests' names
and phone numbers. Do not expose the API beyond localhost (no public host, port forward or
shared network) until authentication exists.
