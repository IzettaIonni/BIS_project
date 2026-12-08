package kz.gymbooking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import kz.gymbooking.support.DatabaseTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Team's gamification schema checks, ported onto the Flyway schema (V3). */
class GamificationSchemaTest extends DatabaseTest {

    private long user(String email, String role) {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, created_at)
                VALUES (?, 'test-hash', ?, ?, now()) RETURNING id
                """, Long.class, email, email, role);
    }

    private long attendedBooking(long clientId) {
        long trainerUser = user("trainer-" + clientId + "@example.test", "TRAINER");
        long trainerId = jdbc.queryForObject("INSERT INTO trainers (user_id) VALUES (?) RETURNING id", Long.class, trainerUser);
        Instant start = Instant.now().plus(1, ChronoUnit.DAYS);
        long classId = jdbc.queryForObject("""
                INSERT INTO gym_classes (name, type, trainer_id, start_time, duration_min, end_time, room, capacity, status)
                VALUES ('Gamification test class', 'yoga', ?, ?, 45, ?, 'Room ' || ?, 8, 'SCHEDULED') RETURNING id
                """, Long.class, trainerId, Timestamp.from(start), Timestamp.from(start.plus(45, ChronoUnit.MINUTES)),
                trainerId);
        return jdbc.queryForObject("""
                INSERT INTO bookings (client_id, class_id, status, booked_at) VALUES (?, ?, 'ATTENDED', now()) RETURNING id
                """, Long.class, clientId, classId);
    }

    @Test
    void gamificationRecordsLinkPointsStreaksAndBadgesToAccountActivity() {
        long client = user("gamification@example.test", "CLIENT");
        long bookingId = attendedBooking(client);
        long workoutId = jdbc.queryForObject("""
                INSERT INTO workout_sessions (user_id, started_at, duration_min, status)
                VALUES (?, now(), 40, 'COMPLETED') RETURNING id
                """, Long.class, client);

        jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, booking_id)
                VALUES (?, 10, 'CLASS_ATTENDANCE', ?)
                """, client, bookingId);
        jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, workout_session_id)
                VALUES (?, 25, 'WORKOUT_COMPLETED', ?)
                """, client, workoutId);
        jdbc.update("""
                INSERT INTO user_streaks
                    (user_id, streak_type, current_count, best_count, started_on, last_activity_on,
                     last_workout_session_id)
                VALUES (?, 'WORKOUT', 3, 5, CURRENT_DATE - 2, CURRENT_DATE, ?)
                """, client, workoutId);
        long badgeId = jdbc.queryForObject("""
                INSERT INTO badges (code, name, description)
                VALUES ('FIRST_WORKOUT_TEST', 'First workout', 'Completed a first workout')
                RETURNING id
                """, Long.class);
        jdbc.update("""
                INSERT INTO user_badges (user_id, badge_id, workout_session_id)
                VALUES (?, ?, ?)
                """, client, badgeId, workoutId);

        assertEquals(35, jdbc.queryForObject("""
                SELECT SUM(points) FROM user_point_transactions WHERE user_id = ?
                """, Integer.class, client));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM user_streaks
                WHERE user_id = ? AND streak_type = 'WORKOUT' AND last_workout_session_id = ?
                """, Integer.class, client, workoutId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM user_badges
                WHERE user_id = ? AND badge_id = ? AND workout_session_id = ?
                """, Integer.class, client, badgeId, workoutId));
    }

    @Test
    void pointsCannotBeLinkedToAnotherUsersBooking() {
        long client = user("points@example.test", "CLIENT");
        long other = user("other-points@example.test", "CLIENT");
        long otherBookingId = attendedBooking(other);

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, booking_id)
                VALUES (?, 10, 'CLASS_ATTENDANCE', ?)
                """, client, otherBookingId));
    }

    @Test
    void pointsCannotBeAwardedTwiceForSameBooking() {
        long client = user("repeat-booking@example.test", "CLIENT");
        long bookingId = attendedBooking(client);

        jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, booking_id)
                VALUES (?, 10, 'CLASS_ATTENDANCE', ?)
                """, client, bookingId);

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, booking_id)
                VALUES (?, 10, 'CLASS_ATTENDANCE', ?)
                """, client, bookingId));
    }

    @Test
    void pointsCannotBeAwardedTwiceForSameWorkout() {
        long client = user("repeat-workout@example.test", "CLIENT");
        long workoutId = jdbc.queryForObject("""
                INSERT INTO workout_sessions (user_id, started_at, duration_min, status)
                VALUES (?, now(), 40, 'COMPLETED') RETURNING id
                """, Long.class, client);

        jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, workout_session_id)
                VALUES (?, 25, 'WORKOUT_COMPLETED', ?)
                """, client, workoutId);

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, workout_session_id)
                VALUES (?, 25, 'WORKOUT_COMPLETED', ?)
                """, client, workoutId));
    }

    @Test
    void pointsRejectUnknownReason() {
        long client = user("invalid-reason@example.test", "CLIENT");

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason)
                VALUES (?, 10, 'UNKNOWN')
                """, client));
    }
}
