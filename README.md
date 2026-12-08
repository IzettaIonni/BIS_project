# Gym Booking Backend

This is my gym booking backend. I use Java 21, Spring Boot, Maven, and PostgreSQL.
The frontend is not part of my current work.

## Project structure

- `controller` contains the API endpoints.
- `dto` contains request and response types.
- `repository` contains database queries.
- `src/main/resources/schema.sql` creates the database tables.
- `src/main/resources/data.sql` adds the demo exercise and workout data.
- `src/main/resources/static/gym-booking-api.yaml` describes the API.

## Database

The visual entity-relationship diagram is in
[docs/database-erd.md](docs/database-erd.md).

Create a PostgreSQL database:

```sql
CREATE DATABASE gym_db;
```

Set the connection details and start the application:

```sh
export DB_URL=jdbc:postgresql://localhost:5432/gym_db
export DB_USERNAME="$(whoami)"
export DB_PASSWORD=
mvn spring-boot:run
```

Spring Boot runs `schema.sql` and `data.sql` when the application starts.
The SQL uses conflict checks so the exercise catalog is not duplicated. The
workout rows marked `Demo chart data` are rebuilt at each start with dates
relative to the current day.

The database has these training tables:

- `muscle_groups` stores muscle group names.
- `exercises` stores exercise names and descriptions.
- `exercise_muscle_groups` links exercises to muscle groups. An exercise can
  use more than one group. Each link is marked as primary or secondary.
- `workout_plans` stores workout plans. `created_by_user_id` is the person who
  created the plan, and `user_id` is the person the plan is for. For a personal
  plan, these can be the same user. A trainer can also create a plan for a client.
- `workout_plan_exercises` stores the ordered exercises in a plan, with target
  sets, reps, and an optional target weight.
- `workout_sessions` stores the user and start time for a workout.
- A workout session can use a plan and has an `IN_PROGRESS`, `COMPLETED`, or
  `CANCELLED` status. `completed_at` stores when it was finished. The existing
  `notes` field is used for the user's comment.
- A session can only reference a plan assigned to the same user. The training
  repository can assemble that user's plans and workout history by account ID;
  authentication and API access to this context are not implemented here.
- `workout_exercises` stores the exercises, sets, reps, and weight actually
  completed in a workout session.
- `user_point_transactions` records a user's point transactions and can link
  points to a booking or workout. The total is calculated from the transactions.
- `user_streaks` stores a user's current and best workout or class-attendance
  streak and links its latest activity to the matching booking or workout.
- `badges` is the badge catalog, and `user_badges` records which badges a user
  earned, with an optional link to the booking or workout associated with it.

Exercise responses list the linked muscle groups and mark each one as primary or
secondary.

The `classes` table also stores scheduled time slots. It keeps the start time,
duration, capacity, available seats, and status. A full slot is identified by
having no available seats.

The `bookings` table links a user to a class. A booking has a status, booking
time, cancellation time, and check-in time. The status can be `BOOKED`,
`CANCELLED`, `ATTENDED`, or `NO_SHOW`. The optional `qr_identifier` is a unique
UUID field reserved for identifying a booking in a QR flow.

The QR identifier is only part of the booking data model. Issuing and checking
QR tokens are not implemented here. Those API endpoints are still stubs.

## Booking and QR API

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/bookings` | Book a scheduled class |
| GET | `/bookings/{bookingId}` | Get booking status and times |
| POST | `/bookings/{bookingId}/cancel` | Cancel a booking |
| POST | `/access/qr-token` | QR token stub |
| POST | `/access/check-in` | QR check-in stub |

The demo data belongs to `demo-chart@gym.local`. This is a sample account for
the chart endpoint and does not have a password. Do not use it as a real user
account.

## Training API

The API base address is `http://localhost:8080/api/v1`.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/muscle-groups` | List muscle groups |
| GET | `/exercises` | List exercises |
| GET | `/exercises?muscleGroupId=1` | List exercises for a muscle group |
| GET | `/demo/training-chart` | Get daily chart data for the last 28 days |
| GET | `/demo/training-chart?from=2026-11-01&to=2026-11-27&interval=WEEK` | Get weekly chart data for a date range |

Chart results include the period, muscle group, workout count, sets, reps, and
training volume in kilograms. An exercise can be linked to both primary and
secondary muscle groups, so its values can appear under more than one group.
Do not add the group totals together to calculate the total for a workout.

The fitness device endpoints and `/users/me/metrics` are still stubs. They are
separate from the exercise and workout data used by the training chart.
AI workout recommendations are not implemented.

## Other API areas

The backend also has endpoints for authentication, users, trainers, classes,
bookings, memberships, and gym access. The full API contract is in
`src/main/resources/static/gym-booking-api.yaml`.
