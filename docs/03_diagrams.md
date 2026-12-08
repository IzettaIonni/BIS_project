erDiagram
    USERS {
        int id PK
        string email UK
        string password_hash
        string full_name
        string role "Member | Admin"
        string preferred_lang "EN | RU | KZ"
        string membership_status
        datetime created_at
    }

    SCHEDULE_SLOTS {
        int id PK
        string title
        string trainer_name
        datetime start_at
        datetime end_at
        int max_capacity
    }

    BOOKINGS {
        int id PK
        int user_id FK
        int slot_id FK
        string status "booked | confirmed | cancelled | missed"
        string qr_token UK
        datetime created_at
        datetime confirmed_at
    }

    EXERCISES {
        int id PK
        string name
        string muscle_group
        string description
    }

    WORKOUT_PLANS {
        int id PK
        int user_id FK
        string title
        datetime created_at
    }

    PLAN_ITEMS {
        int id PK
        int plan_id FK
        int exercise_id FK
        int order_index
        int target_sets
        int target_reps
        float target_weight
    }

    WORKOUT_SESSIONS {
        int id PK
        int user_id FK
        int plan_id FK
        string status "in_progress | completed"
        int duration_seconds
        boolean is_frozen "true after Finish"
        text comment "editable after Finish"
        datetime started_at
        datetime finished_at
    }

    SESSION_EXERCISES {
        int id PK
        int session_id FK
        int exercise_id FK
        int order_index
        int actual_sets
        int actual_reps
        float actual_weight
    }

    USERS ||--o{ BOOKINGS : "makes"
    SCHEDULE_SLOTS ||--o{ BOOKINGS : "reserved in"
    USERS ||--o{ WORKOUT_PLANS : "creates"
    WORKOUT_PLANS ||--o{ PLAN_ITEMS : "contains"
    EXERCISES ||--o{ PLAN_ITEMS : "referenced in"
    USERS ||--o{ WORKOUT_SESSIONS : "performs"
    WORKOUT_PLANS ||--o{ WORKOUT_SESSIONS : "template for"
    WORKOUT_SESSIONS ||--o{ SESSION_EXERCISES : "logs"
    EXERCISES ||--o{ SESSION_EXERCISES : "performed as"