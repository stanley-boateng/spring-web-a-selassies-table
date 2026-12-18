# Design note: retry-safe reserve-a-table

## 1. Problems, ranked by severity to the business

| # | Problem | Harm to the business | Addressed by |
|---|---|---|---|
| **1** | **A retried request creates a duplicate reservation** | A timeout on a diner's phone leaves a ghost booking holding a table: a no-show, or a table that could have been sold | Idempotency-Key (section 2) |
| **2** | **The same slot can be booked twice, with no clear 409** | Two parties arrive for one table at a busy time | Clash check, 409 `SLOT_TAKEN` |
| **3** | **Check-then-save is not atomic** | Two requests arriving together both get through, so #1 and #2 return under load | Atomic key store, and one lock around clash check-plus-save that the legacy writes share too (section 5) |
| **4** | **History is lost** (hard `DELETE`, `PUT` overwrites) | A disputed booking cannot be reconstructed, which the owner asked for directly | Statuses, soft delete (`DELETE` marks a booking cancelled, nothing is removed from storage), a history log that is only added to. The legacy routes still lose history (section 9) |
| **5** | **There is no booking length** | Bookings at 19:00 and 19:15 on one table do not count as a clash, so the fix for #2 is weak | Fixed 2-hour seating, last seating at 22:00 |
| **6** | **Party size is not checked against seats** | Six guests on a two-seat table, found out at the door | A basic rule: **422 `PARTY_TOO_LARGE`** |
| **7** | **Deleting a table leaves its reservations behind** | Guests confirmed for a table that does not exist | Not covered: legacy route, must stay unchanged (section 9) |
| **8** | **Error responses come in two shapes** | The booking app cannot reliably tell a guest what went wrong | One `ApiError` shape with a `code` field |
| **9** | **Bookings in the past are accepted** | Bad data, low harm | Date and time checked together against the restaurant's clock (section 3) |

### Why #1 is number 1

1. **It happens in normal use.** It needs only a slow connection and a retry, which happens
   routinely. Problems #2 and #3 need two diners competing for the same slot.
2. **No one can see it.** The diner believes they hold one booking and the system holds two.
   The restaurant finds out only after the table has sat empty.
3. **Fixing #2 cannot fix it, and makes it worse.** With only a clash check, the retry hits the
   diner's own first booking and gets **409 "table taken"**. A diner whose booking worked is
   told it failed, books elsewhere, and the first booking becomes a no-show. Only a mechanism
   that recognises "the same request again" solves it.
4. **The owner puts it first.** Of everything she asked for, this is the one she wants "above
   all".

**Why #2 is second, not first:** it causes more visible harm on the night, but it happens less
often. Its fix (a clash check) is simple once #1 is solved, while #1 needs a design of its own.

### Outside the ranking

Storage is in memory, so a restart wipes every booking. The starter is built this way on
purpose and no database was asked for. To limit the damage, history is written through its own
repository interface, so moving it to a database changes one class and nothing else
(section 3).

## 2. Retry-safety mechanism (decided)

- Every create must send an **`Idempotency-Key`** header. The app makes up a new UUID for each
  booking attempt and sends the same key on every retry of that attempt. **Whenever the diner
  changes anything in the booking, the app must make a new key:** a changed booking is a new
  request, not a retry.
- **Key format:** any non-blank value up to 255 characters; a UUID is recommended. A missing,
  blank or too-long key returns **400** with a field error on `Idempotency-Key`. An optional key
  would leave the guarantee open to any app that forgets it.
- **Fingerprint:** each key is stored with a fingerprint of the *validated request values*
  (table, date, time, party size, guest name, phone), not of the raw JSON text. A retry whose
  JSON differs only in spacing or field order is therefore still recognised as the same request.
  - Guest name and phone are **trimmed** of leading and trailing spaces before they are
    checked, fingerprinted and stored, so a stray space added by a form does not turn a retry
    into a "different" request.
  - Nothing else is normalised. **Names keep their case** ("Yaa" and "yaa" are different): a
    retry resends exactly what was sent before, so a change of case means the diner edited
    the booking, and an edited booking needs a new key.
- A replayed retry returns **201 Created** with the same body and Location header, plus
  **`Idempotent-Replayed: true`**. To the app, a retry looks exactly like a first success.
- The same key with a different body returns **422 `KEY_REUSED`**. This holds whatever
  happened to the first request, **including when it failed**. A key names one booking
  attempt. If the server accepted a new body under an old key, it could no longer tell a retry
  from an edit, and a late retry of the old body could then replace or duplicate the new one.
  A refused key therefore stays tied to its first body; the app fixes the request and sends it
  with a new key.
- **A failed request keeps its key**, marked `FAILED` with its fingerprint. Sending the same
  body again runs it from scratch: nothing was created, so that is safe, and the slot may have
  freed up since. Sending a different body with that key is still **422**.
- Keys are kept for as long as the in-memory store lives, with no limit. A production system
  would expire them (for example after 24 hours).

## 3. Resource model

- **Booking** (decided: a new resource at `/api/bookings`, kept apart from the legacy
  `/api/reservations`): `id`, `tableId`, `date`, `time`, `partySize`, `guestName`, `phone`,
  `status`. When it was made is the time of its `CREATED` event in `/history`, so it is stored
  once. Bookings are the retry-safe, history-keeping path; reservations are the
  path the current app depends on. Keeping them apart means the new guarantees hold for every
  booking, with no "it depends whether the client sent a key".
- **Status:** `CONFIRMED` or `CANCELLED`, and nothing else. A booking always means a real
  booking. It is soft deleted: `DELETE` marks it cancelled and nothing is removed from storage.
  Waitlist states live on their own resource (section 6).
- **BookingEvent:** `bookingId`, `type` (`CREATED`, `CANCELLED`), `at`, and a snapshot of the
  booking. Events are only ever added, never changed, and this is the history.
- **Refused requests are not kept (decided).** An earlier draft logged every refused request
  with the guest's name and phone. It was dropped: the owner asked for the history of
  *bookings*, a refused guest already gets a clear 409 or 422 at the moment it happens, nobody
  could read the log, and it kept personal data of people who never became guests. If the
  owner later wants to know how many parties were turned away, that can be added as its own
  log, without names and phones, beside the booking feature.
- **History storage:** `BookingEvent` is written through a dedicated history repository
  interface. Today it is backed by memory, like the rest of the starter;
  moving history to a database means replacing that one implementation.
- **IdempotencyRecord:** `key`, the fingerprint, `state` (`IN_PROGRESS`, `COMPLETED` or
  `FAILED`), and `bookingId` once completed. Section 5 explains the states.
- **Slot (decided):** one table, one date, a start time and a fixed **2-hour seating**. A booking
  holds its table from its start time until two hours later, so two bookings clash if their
  times overlap on the same table: 19:00 and 20:30 on T2 clash, 19:00 and 21:00 do not. The
  check also reads legacy reservations, treating each as a 2-hour seating too. The length is one
  named constant, not repeated through the code.
- **Last seating (decided): 22:00.** Every seating must end by midnight, so a booking may start
  no later than 22:00; a later time returns **400** with a field error on `time`. The clash
  check still compares date and time together and also reads the day before and after, because
  a legacy reservation can start after 22:00 and run into the next morning. Both the
  2-hour length and the 22:00 last seating are our assumptions on the owner's behalf; she
  should confirm them, and each is one named constant.
- **Not in the past (decided):** the date and time are checked **together** in the service,
  against the server's clock in the restaurant's time zone (**Africa/Accra**). A start before
  the current moment returns **400** with a field error on `date`. Checking the two parts apart
  would be wrong: the time alone would refuse 10:00 tomorrow when it is 17:00 today. The clock
  is a named bean, `restaurantClock`, so tests can set it to a fixed moment.
- **Booking horizon (decided): 90 days.** A date more than 90 days after today returns **400**
  with a field error on `date`, for bookings and the availability lookup alike. Without it, a
  booking in the year 999999999 was accepted. 90 days is our assumption on the owner's behalf.
- **Largest party (decided): 20.** A `partySize` above 20 returns **400** with a field error on
  `partySize`, before any table is looked at. It is well above the largest table, so it only
  stops nonsense values; a party that does not fit its table still gets **422**. The owner
  should confirm the number.

## 4. Endpoints

| Verb | URI | Success | Errors |
|---|---|---|---|
| POST | `/api/bookings` (needs `Idempotency-Key`) | **201** + Location | 400, 404, 409, 410, 422 |
| GET | `/api/bookings/{id}` | 200 | 404 unknown, **410** cancelled |
| GET | `/api/bookings?date=` | 200 (confirmed bookings only) | 400 |
| DELETE | `/api/bookings/{id}` | **204** (also on a repeat) | 404 |
| GET | `/api/bookings/{id}/history` | 200 (also for a cancelled booking) | 404 |
| GET | `/api/tables/availability?date=&time=&partySize=` | 200 (section 7) | 400 |

`/history` returns a list of events, oldest first, each `{type, at, booking}` where `booking`
is the snapshot taken at that moment.

What each error means on `POST /api/bookings`:

- **400:** missing, blank or too-long `Idempotency-Key`; bad input, including a party size
  that is not 1 to 20; a start in the past; a date more than 90 days ahead; or a start after
  the last seating. Each comes with detail for the field concerned.
- **404:** the table does not exist.
- **409 `SLOT_TAKEN`:** the table is already booked for an overlapping time.
- **409 `REQUEST_IN_PROGRESS`:** the same key is still being processed. Sent with
  `Retry-After: 1`, so the app knows when to try again.
- **410 `BOOKING_CANCELLED`:** a retry of a request whose booking has since been cancelled
  (section 5, step 7).
- **422 `KEY_REUSED`:** the same key arrived with a different body.
- **422 `PARTY_TOO_LARGE`:** the party is larger than the table's seats. It is 422, not 400,
  because the request is well formed and only breaks a rule about stored data; it is not 409,
  because waiting will not help: the table will never be big enough.

**Order of checks on `POST /api/bookings`:** input (400) → key (replay, 410, 409 in progress,
or 422) → table exists (404) → party fits (422) → clash (409) → save (201). Invalid input is
rejected before the key is stored, so the app can fix the input and resend with the same key.
One consequence: a retry that arrives after the booking's start time gets 400. Retries arrive
within seconds, so this only affects a booking made for the current minute.

**The legacy routes take part in the lock (decided).** `POST` and `PUT /api/reservations`
run the same clash check under the same lock as bookings, and refuse an overlapping
reservation with **409 `SLOT_TAKEN`**. A `PUT` does not clash with the reservation it is
moving. Nothing else about the legacy routes changes: they keep no history, and they do not
get the key, party-size, past-date or last-seating rules, so the app that depends on them
keeps working. Until now a legacy request could double-book; refusing that is a deliberate
change of behaviour, and no existing test depends on it.

### Cancelling: `DELETE` as a soft delete (decided)

| Request | Response | What is stored |
|---|---|---|
| `DELETE /api/bookings/7` | **204 No Content** | Status becomes `CANCELLED`; a `CANCELLED` event is added. Nothing is removed. The slot is free again. |
| `DELETE /api/bookings/7` again (a retry) | **204** | Nothing new: already cancelled, so no second event |
| `GET /api/bookings/7` | **410 Gone** | |
| `GET /api/bookings?date=…` | Booking not listed | |
| `GET /api/bookings/7/history` | **200**: `CREATED` and `CANCELLED` events | |

**410 Gone** says "this existed and was removed on purpose", unlike 404 "never heard of it".
Its body is the usual `ApiError` with `code: BOOKING_CANCELLED`. The client sees normal delete
semantics; the restaurant keeps the full record.

**Why `DELETE` and not `POST /api/bookings/{id}/cancellation`:**

- **Consistent with the existing API.** The app already cancels with
  `DELETE /api/reservations/{id}`; the same verb for the same action on bookings means nothing
  new to learn.
- **Safe to repeat by the HTTP standard.** `DELETE` is defined as idempotent. `POST` is not, so
  `/cancellation` would need our own argument that it is safe to repeat, plus a decision on
  whether a cancellation is a resource (201 and Location) or an action (200).
- **History is not lost.** The one thing `/cancellation` does better, showing the cancelled
  booking directly, is covered by `/history`, which is where a dispute is settled.
- **No speculative features.** A cancellation reason or a list of cancellations would favour
  `/cancellation`, but nobody has asked for them. If they are needed, adding a route later
  breaks no one.

**Error shape:** the existing `ApiError` plus a `code` field. Adding a field does not break
current clients or tests.

## 5. Same request sent twice

| Step | Request | What the service does | Response | State afterwards |
|---|---|---|---|---|
| 1 | Key K, body B | Stores K as `IN_PROGRESS` in one atomic step, takes the lock, checks for a clash, saves the booking, releases the lock, records `CREATED`, marks K `COMPLETED` | **201** + Location | 1 booking, 1 event |
| 2 | K, B again (a retry) | Finds K `COMPLETED` with a matching fingerprint, loads the booking | **201**, same body, `Idempotent-Replayed: true` | **Still 1 booking, 1 event** |
| 3 | K, a different body | Fingerprint does not match | **422 `KEY_REUSED`** | Unchanged |
| 4 | K while step 1 is still running | Finds K `IN_PROGRESS` | **409** with `Retry-After: 1`, so the app retries | Unchanged |
| 5 | K, B after step 1 failed (404, 409 or 422 `PARTY_TOO_LARGE`) | Step 1 marked K `FAILED`. The fingerprint matches, so the request runs from scratch: nothing was created, so that is safe | Whatever a fresh run gives (201 if the slot has freed up) | A booking only if this run succeeds |
| 6 | K, a different body, after step 1 failed | Finds K `FAILED`; fingerprint does not match | **422 `KEY_REUSED`** | Unchanged |
| 7 | K, B after the booking from step 1 was cancelled | Finds K `COMPLETED`, loads the booking, sees it is `CANCELLED` | **410 `BOOKING_CANCELLED`** | Unchanged: the booking stays cancelled |
| 8 | K, B after step 1 hit an unexpected error (for example a bug or an out-of-memory error between storing K and saving) | Step 1 marked K `FAILED` on its way out, then let the error through. The fingerprint matches, so the request runs from scratch | Whatever a fresh run gives | As step 5 |

**Why step 7 is 410 and not a 201 showing `CANCELLED`:** apps act on the status code. A 201
would read as "you are booked", and a diner could turn up for a table that was given away. A
410 tells the app plainly that the booking exists but is no longer live, matches what
`GET /api/bookings/{id}` says, and never brings the booking back.

### The key states

```
           first request              success
 (none) ──────────────────► IN_PROGRESS ────────► COMPLETED
                                 │  ▲
             any failure,        │  │ same body sent again
             in a finally block  ▼  │ (one atomic swap)
                                FAILED
```

- **`IN_PROGRESS`:** claimed by a request that has not finished. Anyone else with this key gets
  409 and `Retry-After: 1`.
- **`COMPLETED`:** the booking was saved. Every retry gets the stored booking back (201), or 410
  if it has been cancelled.
- **`FAILED`:** nothing was saved. **Any failure marks the key `FAILED`**, not only a 404, 409 or
  422: the marking sits in a `finally` block, so an unexpected error cannot leave the key stuck
  in `IN_PROGRESS`, where every retry would get 409 for ever. The error itself is not swallowed;
  it still reaches the caller. A retry with the same body swaps `FAILED` back to `IN_PROGRESS` in
  one atomic step, so two such retries cannot both run. The outcome is written the same way:
  it replaces the request's own `IN_PROGRESS` claim in one atomic step, and nothing can store a
  key's record unconditionally, so an outcome can never overwrite a newer record.

### The lock

- **The key** is claimed with a single atomic "store if absent" on a concurrent map. Of two
  requests with the same key, exactly one claims it; the other sees `IN_PROGRESS` and gets 409.
- **The slot** is protected by **one lock for the whole restaurant**. Under it the service
  reads the overlapping bookings and reservations for the table, decides, and saves, so nothing
  can be saved between the check and the save. Bookings and the legacy `POST`/`PUT` take the
  same lock, which closes the gap where a legacy write could slip in between a booking's check
  and its save. Of two requests for one slot, one gets 201 and the other 409.
- **One lock, not one per table:** a restaurant takes a few bookings a minute and the locked
  work is a lookup in memory, so the wait is negligible, and a single lock is far easier to get
  right. A lock per table can come later without changing the API.
- **Only the clash check and the save are under the lock.** Validation, the key and the table
  lookup happen before it; the history event is written after it.
- **This holds within one running instance,** which is what the in-memory starter is. Several
  instances would need the guarantee from a shared store, for example a database unique
  constraint or a database lock.

## 6. How the waitlist fits without a rewrite

The tempting way to add a waitlist is to make `POST /api/bookings` return "202, you're
waitlisted" for a full slot instead of 409. That changes a published contract, which is the
redesign the owner wants to avoid. Putting `WAITLISTED` or `OFFERED` on Booking would also
make `GET /api/bookings?date=` return entries that are not real bookings, breaking any client
that counts them as confirmed covers.

So the design keeps the two apart:

- **The waitlist is its own resource, added later:** for example `POST /api/waitlist-entries`,
  with its own statuses (`WAITING`, `OFFERED`, `ACCEPTED`, `EXPIRED`). It reuses the same
  Idempotency-Key handling, so joining the queue is retry-safe from day one.
- **Booking keeps its meaning:** `CONFIRMED` or `CANCELLED` only.
- **409 `SLOT_TAKEN` stays as it is.** A link to join the waitlist can be added to its body
  later; adding a field does not break existing clients.
- **Cancelling records a `CANCELLED` event.** That event is the hook the waitlist listens to,
  to offer the freed table to the next diner. The availability lookup (section 7) finds which
  table fits the next party. Accepting an offer creates an ordinary booking through the same
  service, with the same clash check.

Adding the waitlist is therefore new code beside the booking feature, not a change to it.

## 7. Improvement: availability lookup

**`GET /api/tables/availability?date=2026-12-24&time=19:30&partySize=4`** returns the tables
that are free for that seating and big enough for the party, smallest fitting table first.

**What it is worth to the restaurant:**

- **Fewer guests turned away.** Today a host on the phone can only try a table and see whether
  it is refused, one 409 at a time. With the lookup they see every option at once and can offer
  "not the window, but the terrace is free".
- **Better use of the room.** Listing the smallest fitting table first steers a couple away
  from the six-seat table, keeping it free for a large party later that evening.
- **It is the waitlist's helper.** When a booking is cancelled, the same lookup finds which
  waiting party the freed table now fits.

**Rules:**

- The same checks as a booking: a date and time not in the past, a date no more than 90 days
  ahead, a start no later than 22:00, a party size from 1 to 20. Bad input returns **400** with field detail. The time is
  written `HH:mm`, as in a booking.
- When no table fits, the answer is **200 with an empty list**, not 404: the search worked and
  found nothing, which is the host's cue to offer another time.
- A table counts as free when no confirmed booking and no legacy reservation overlaps the
  2-hour seating, using the same overlap rule as the clash check (one shared piece of code).
- It only reads, so it needs no key and no lock. The answer is a snapshot: a table listed as
  free can be taken a moment later, and the booking then gets the usual 409. The app should
  treat the list as a suggestion and the booking response as the answer.
- It returns the existing `TableResponse` shape, so the app already knows how to read it.

## 8. Test plan

**Automated tests**, run with `mvn test`:

| Area | Test | Expected |
|---|---|---|
| Create | Valid booking with a new key | 201, Location, `CONFIRMED` |
| Retry | Same key and body again | 201, `Idempotent-Replayed: true`, still one booking |
| Retry | Same key and body, JSON fields reordered | Replayed |
| Retry | Same key, different body | 422 `KEY_REUSED` |
| Retry | Same key while the first is `IN_PROGRESS` | 409 `REQUEST_IN_PROGRESS`, `Retry-After: 1` |
| Retry | Same key and body after a 404 or 409 | Runs again; 201 if the slot has freed up |
| Retry | Same key, different body after a failure | 422 `KEY_REUSED` |
| Retry | **Retry after the booking was cancelled** | **410 `BOOKING_CANCELLED`**, booking stays cancelled |
| Retry | **An unexpected error after the key is stored** (a repository fake that throws) | The error reaches the caller; the key is `FAILED`, **not left `IN_PROGRESS`**; a retry runs again |
| Concurrency | **Two threads, same key and body, released together** | **One booking**; the other gets a replay or 409 |
| Concurrency | **Two threads, different keys, one slot** | **One 201 and one 409 `SLOT_TAKEN`** |
| Concurrency | **A legacy POST racing a new booking for one slot** | **One success and one 409**, never both |
| Slot | **19:00 then 21:00 on one table** | **Both 201** |
| Slot | **19:00 then 20:30 on one table** | **201 then 409** |
| Slot | A booking overlapping a legacy reservation | 409 |
| Slot | Start at 22:00 / 22:01 | 201 / 400 on `time` |
| Slot | A cancelled booking's slot | Free again: 201 |
| Rules | Past date-time, using a fixed `restaurantClock` | 400 on `date` |
| Rules | 10:00 tomorrow when the clock says 17:00 today | 201 |
| Rules | Party larger than seats | 422 `PARTY_TOO_LARGE` |
| Rules | Unknown table | 404 |
| Input | Missing, blank or 256-character key | 400 on `Idempotency-Key` |
| Input | Missing or invalid fields; names with surrounding spaces; a name over 100 characters, a phone that is not a phone number; a body that is not JSON or has a value of the wrong type | 400 per field; spaces trimmed |
| Error shape | Unknown path, wrong verb, wrong media type, an unexpected fault | 404, 405 with `Allow`, 415, 500, all as `ApiError` |
| Reads | Get, list by date (confirmed only), get a cancelled booking | 200, 200, 410 |
| Cancel | Delete, delete again, history | 204, 204 and no second event, `CREATED` + `CANCELLED` |
| Availability | Free tables, a taken table, a cancelled booking's table, a table too small, nothing fits, bad input | Listed smallest first, not listed, listed, not listed, empty 200, 400 |
| API description | Required key, every status and header per endpoint, the `ApiError` shape, the committed `docs/openapi.json` | Documented; the committed copy matches the code |
| Legacy | The 13 existing tests, unchanged | All pass |
| Legacy | Legacy POST or PUT onto a taken slot | 409 `SLOT_TAKEN` |

The concurrency tests start their threads on an executor and release them together from a
latch, then assert on the stored state, not only on the responses. They are repeated many times
in one run so that a race that slips through occasionally still shows up.

**Coverage:** the target is 100% of statements and branches, measured with JaCoCo. Coverage
only shows what the tests never reached; the evidence that the tests check behaviour is that
each one fails when its rule is removed. The measured figures, and what the tests still do
not prove, are in the [coverage note](coverage-note.md).

## 9. Known gaps

- **One instance only.** The lock and the key store live in memory. Several instances would
  need a shared store (section 5).
- **Legacy history.** A legacy `PUT` overwrites a reservation and a legacy `DELETE` removes it,
  so the legacy path still loses history. Only bookings keep it.
- **Legacy rules.** Legacy reservations do not get the key, party-size, phone-format, past-date or
  last-seating rules, so the current app keeps working. They do get the clash rule, across
  midnight too.
- **Deleting a table.** `DELETE /api/tables/{id}` can delete a table that still has confirmed
  bookings or reservations. Changing it would change a route the app depends on.
- **No authentication.** Anyone who can reach the API can create, read and cancel bookings and
  read history, including phone numbers. That is the starter's existing state; production would
  need staff and app credentials before go-live. Until then the API must not be exposed beyond
  localhost.
- **No limits on stored keys.** Idempotency keys are kept until restart (section 2). Guest
  name (100 characters) and phone (7 to 15 digits) are bounded, so one request
  cannot store an unbounded value. Legacy reservations and tables are bounded too: text up to
  100 characters, party size and seats up to 20.
- **Little operational logging.** Only unexpected faults (500) are logged. Keys marked
  `FAILED` and cancellations are not; adding id-only logs (never names or phones) is the
  first step before running this in production.
- **Personal data in `toString()`.** The booking records print the guest's name and phone if
  logged whole. Nothing logs them today; a masked `toString()` would make that safe for good.
- **Availability reloads the day's bookings per table.** Cheap in memory; with a database it
  should load the date's seatings once.
