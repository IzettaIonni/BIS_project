# Database ER Diagram

```mermaid
erDiagram
    users ||--o{ memberships : "has"
    users ||--o{ classes : "trains"
    users ||--o{ bookings : "makes"
    classes ||--o{ bookings : "contains"

    exercises ||--o{ exercise_muscle_groups : "targets"
    muscle_groups ||--o{ exercise_muscle_groups : "is targeted by"

    users ||--o{ workout_plans : "creates"
    users ||--o{ workout_plans : "is assigned"
    workout_plans ||--o{ workout_plan_exercises : "contains"
    exercises ||--o{ workout_plan_exercises : "used in"

    users ||--o{ workout_sessions : "performs"
    workout_plans o|--o{ workout_sessions : "uses"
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

    users {
        bigint id PK
        varchar full_name
        varchar email UK
        varchar phone
        varchar password_hash
        varchar role
        timestamp_with_timezone created_at
        integer token_version
    }

    memberships {
        bigint id PK
        bigint user_id FK
        varchar plan_name
        date starts_on
        date ends_on
        integer visit_limit
        integer visits_remaining
        integer price_kzt
        varchar status
    }

    classes {
        bigint id PK
        varchar name
        varchar type
        bigint trainer_id FK
        timestamp_with_timezone start_time
        integer duration_min
        varchar room
        integer capacity
        integer available_seats
        varchar status
    }

    bookings {
        bigint id PK
        bigint user_id FK
        bigint class_id FK
        varchar status
        timestamp_with_timezone booked_at
        timestamp_with_timezone cancelled_at
        timestamp_with_timezone checked_in_at
        uuid qr_identifier UK
        uuid idempotency_key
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
        timestamp_with_timezone created_at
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
        timestamp_with_timezone started_at
        integer duration_min
        varchar status
        timestamp_with_timezone completed_at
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
        timestamp_with_timezone created_at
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
        timestamp_with_timezone updated_at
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
        timestamp_with_timezone awarded_at
        bigint booking_id FK
        bigint workout_session_id FK
    }
```
