ALTER TABLE user_point_transactions
    ADD CONSTRAINT ck_points_reason
    CHECK (reason IN (
        'WORKOUT_COMPLETED',
        'CLASS_ATTENDANCE',
        'BADGE_AWARD',
        'MANUAL_ADJUSTMENT'
    ));

CREATE UNIQUE INDEX uq_points_booking_once
    ON user_point_transactions (user_id, booking_id)
    WHERE booking_id IS NOT NULL;

CREATE UNIQUE INDEX uq_points_workout_once
    ON user_point_transactions (user_id, workout_session_id)
    WHERE workout_session_id IS NOT NULL;
