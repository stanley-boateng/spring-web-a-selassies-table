# Coverage note

## The numbers

`mvn test` runs 148 tests and measures them with JaCoCo 0.8.14.

| Measure | Covered |
| --- | --- |
| Lines | 460 of 460 (100%) |
| Branches | 74 of 74 (100%) |
| Classes measured | 48 |

The report is written to `target/site/jacoco/index.html`.

**The build enforces it.** `jacoco:check` fails `mvn test` when line or branch coverage drops
below 100%. Each run is measured on its own (`append` is off), so data left over from an
earlier run cannot hide a gap. That happened once while setting this up: a test was removed,
and the build still passed on the old run's data until appending was turned off.

**One class is excluded:** `RestaurantApiApplication`. It only calls `SpringApplication.run`.
The tests start the Spring context without it, and calling it from a test would start a real
server on a network port.

## How the last gaps were closed

The first measurement showed 99% of lines and 98% of branches. Each miss was checked to see
whether behaviour was untested or the code was simply unreachable:

| Miss | What it meant | Done |
| --- | --- | --- |
| `TableService.get` / `TableController.get` | The starter's `GET /api/tables/{id}` had no test for a table that exists, so nothing showed this existing endpoint still works | Added `TableApiTest.getsATableById` |
| A branch in `Seating.overlaps` | No test showed that the same table at the same time on another day is not a clash. The API never reaches this case, since it loads one date's bookings, but `overlaps` is the clash rule and must be right by itself | Added `SeatingTest` |
| `RestaurantApiApplication.main` | Not behaviour: the entry point | Excluded, as above |

No test was written only to raise the number.

## What 100% does not prove

Coverage shows that each line ran during a test, not that a test would notice if it were
wrong. Three things were done about that:

- **Each new test was seen failing first**, for the expected reason, before the code that
  makes it pass was written.
- **The key safeguards were broken on purpose, and the tests caught it.** The change was
  undone each time:

  | Broken on purpose | Caught by |
  | --- | --- |
  | The slot lock removed from `SlotGuard` | Both concurrent slot-race tests in `ConcurrentBookingTest` |
  | The atomic key claim replaced with a check, then a save | The same-key race test |
  | The atomic swap removed from cancel | `BookingServiceTest`: a lost cancel race recorded a second `CANCELLED` event |
  | The smallest-first sort removed from availability | `AvailabilityApiTest.listsSmallerTableFirst_WhenItWasAddedAfterBiggerOnes` |
  | The date comparison removed from `Seating.overlaps` | `SeatingTest` |
  | The table check removed from the legacy update | `ReservationUpdateApiTest` |
  | The legacy update allowed to overlap any reservation | `SlotClashApiTest.refusesLegacyMove_WhenAnotherReservationHoldsTheSlot` |

- **Mutation testing (PIT) was run once, by hand, outside the build.** It killed 143 of 149
  mutants. Two survivors were real gaps in the legacy update path, now covered by the last
  two rows above. The rest are listed under Limits. PIT is not part of `mvn verify`; adding
  it is the next step if the team adopts it.

## Limits

- **The concurrency tests show the races are handled, not that they cannot happen.** Each
  runs 50 rounds of simultaneous requests and fails if any round double-books. A race too
  rare for 50 rounds would not show. The guarantee also holds only within one running instance
  (design note, section 9).
- **The starter's tests were kept as they were.** `TableApiTest` and `ReservationApiTest` keep
  the starter's naming and layout, and all 13 still pass, so the legacy routes answer
  successful requests as before.
  The one test added to `ReservationApiTest` follows that file's style. Later tests of the
  legacy routes, in `ReservationUpdateApiTest` and `SlotClashApiTest`, use the new style.
- **Four mutants from the PIT run are still not caught.** None is a missing business rule:
  - In `BookingRepository`, the failed path of the atomic swap is only reached in a race.
  - In `SlotGuard`, removing the unlock goes unnoticed while each test thread takes the lock
    once.
  - `Reservation.getPhone` is never asserted.
  - In `GlobalExceptionHandler`, the lambda that picks the innermost field name never runs on
    a path with two names.
- **The OpenAPI tests check the documented contract, not the running server.** The served spec
  and `docs/openapi.json` are compared on every run. Swagger UI itself was not opened during
  this work.
