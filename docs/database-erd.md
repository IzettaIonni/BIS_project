# Database ER Diagram

The diagram reflects the Flyway schema in `db/migration` and its development
seed data.

```mermaid
erDiagram
    users ||--o| trainers : "profile"
    trainers ||--o{ trainer_specializations : "has"
    trainers ||--o{ gym_classes : "leads"

    users ||--o{ bookings : "books"
    gym_classes ||--o{ bookings : "has"
    users ||--o{ memberships : "owns"
    membership_plans ||--o{ memberships : "defines"

    users ||--o{ visits : "checks in"
    bookings o|--o{ visits : "may record"
    users ||--o{ devices : "connects"
    users ||--o{ metrics : "has"
    devices ||--o{ metrics : "records"

    exercises ||--o{ exercise_muscle_groups : "targets"
    muscle_groups ||--o{ exercise_muscle_groups : "is targeted by"
    users ||--o{ workout_plans : "creates"
    users ||--o{ workout_plans : "is assigned"
    workout_plans ||--o{ workout_plan_exercises : "contains"
    exercises ||--o{ workout_plan_exercises : "used in"
    users ||--o{ workout_sessions : "performs"
    workout_plans o|--o{ workout_sessions : "is used by"
    workout_sessions ||--o{ workout_exercises : "contains"
    exercises ||--o{ workout_exercises : "performed as"

    users ||--o{ user_point_transactions : "earns"
    bookings o|--o{ user_point_transactions : "may award"
    workout_sessions o|--o{ user_point_transactions : "may award"
    users ||--o{ user_streaks : "has"
    bookings o|--o{ user_streaks : "latest class activity"
    workout_sessions o|--o{ user_streaks : "latest workout"
    users ||--o{ user_badges : "earns"
    badges ||--o{ user_badges : "is awarded"
    bookings o|--o{ user_badges : "may award"
    workout_sessions o|--o{ user_badges : "may award"
    users ||--o{ refresh_tokens : "has"
    users ||--o{ assistant_messages : "exchanges"

    users {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar phone
        varchar role
        timestamptz created_at
    }

    trainers {
        bigint id PK
        bigint user_id FK, UK
        text bio
        varchar photo_url
    }

    trainer_specializations {
        bigint trainer_id PK, FK
        varchar specialization PK
    }

    gym_classes {
        bigint id PK
        varchar name
        varchar type
        bigint trainer_id FK
        timestamptz start_time
        integer duration_min
        timestamptz end_time
        varchar room
        integer capacity
        varchar status
    }

    bookings {
        bigint id PK
        bigint client_id FK
        bigint class_id FK
        varchar status
        timestamptz booked_at
        timestamptz cancelled_at
        timestamptz checked_in_at
        uuid idempotency_key
    }

    membership_plans {
        bigint id PK
        varchar name
        integer duration_days
        integer visit_limit
        integer price
    }

    memberships {
        bigint id PK
        bigint client_id FK
        bigint plan_id FK
        date start_date
        date end_date
        integer visits_left
        varchar status
    }

    visits {
        bigint id PK
        bigint user_id FK
        varchar gate
        timestamptz checked_in_at
        bigint booking_id FK
    }

    devices {
        bigint id PK
        bigint user_id FK
        varchar provider
        varchar name
        varchar status
        timestamptz connected_at
        timestamptz last_sync_at
    }

    metrics {
        bigint id PK
        bigint user_id FK
        bigint device_id FK
        varchar type
        double value
        varchar unit
        timestamptz recorded_at
    }

    muscle_groups {
        bigint id PK
        varchar name UK
        text description
    }

    exercises {
        bigint id PK
        varchar name UK
        text description
    }

    exercise_muscle_groups {
        bigint exercise_id PK, FK
        bigint muscle_group_id PK, FK
        varchar role
    }

    workout_plans {
        bigint id PK
        bigint created_by_user_id FK
        bigint user_id FK
        varchar name
        text description
        timestamptz created_at
    }

    workout_plan_exercises {
        bigint plan_id PK, FK
        integer position PK
        bigint exercise_id FK
        integer target_sets
        integer target_reps
        numeric target_weight_kg
    }

    workout_sessions {
        bigint id PK
        bigint user_id FK
        bigint plan_id FK
        timestamptz started_at
        integer duration_min
        varchar status
        timestamptz completed_at
        text notes
    }

    workout_exercises {
        bigint id PK
        bigint workout_id FK
        bigint exercise_id FK
        integer sets_count
        integer reps_per_set
        numeric weight_kg
    }

    user_point_transactions {
        bigint id PK
        bigint user_id FK
        integer points
        varchar reason
        bigint booking_id FK
        bigint workout_session_id FK
        timestamptz created_at
    }

    user_streaks {
        bigint id PK
        bigint user_id FK
        varchar streak_type
        integer current_count
        integer best_count
        date started_on
        date last_activity_on
        bigint last_booking_id FK
        bigint last_workout_session_id FK
        timestamptz updated_at
    }

    badges {
        bigint id PK
        varchar code UK
        varchar name
        text description
    }

    user_badges {
        bigint user_id PK, FK
        bigint badge_id PK, FK
        timestamptz awarded_at
        bigint booking_id FK
        bigint workout_session_id FK
    }

    refresh_tokens {
        bigint id PK
        bigint user_id FK
        varchar token_hash UK
        timestamptz expires_at
        boolean revoked
    }

    assistant_messages {
        bigint id PK
        bigint user_id FK
        varchar role
        text text
        varchar source
        timestamptz created_at
    }

    used_qr_nonces {
        varchar nonce PK
        timestamptz expires_at
    }
```
