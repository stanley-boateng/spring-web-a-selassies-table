# Selassie's Table: Reservations API

Starter repository for the **Spring Web Fundamentals** applied lab. Read the lab
brief alongside this repository; it explains the business, what you must deliver,
and how your work is assessed.

## What this is

The working, layered Spring Boot API (Spring Boot 4.1, JDK 21) that Selassie's Table's
booking app uses today: controller, service and repository layers, request and response
DTOs with validation, and a global error handler. It stores data in memory.

## Running it

Needs JDK 21 and Maven.

```bash
mvn spring-boot:run      # starts the API on http://localhost:8080
mvn test                 # runs the tests and fails below 100% line or branch coverage
```

The coverage report is written to `target/site/jacoco/index.html`. What the figure does and
does not prove is in [docs/coverage-note.md](docs/coverage-note.md).

The API description is at `http://localhost:8080/swagger-ui.html`. A copy is committed in
[docs/openapi.json](docs/openapi.json); `ApiSpecTest` fails when it no longer matches the code
and writes the current spec to `target/openapi.json` to copy over it.

## The endpoints today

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
| DELETE | `/api/reservations/{id}` | Cancel a reservation |

The booking app depends on these endpoints, and the existing tests describe how they
behave today. Both must still hold when you are done.

## What to hand in

See the lab brief. You will talk through your work in a live review.
