package kz.gymbooking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import kz.gymbooking.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
class GamificationSchemaTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository users;

    @Test
    @Transactional
    void gamificationRecordsLinkPointsStreaksAndBadgesToAccountActivity() {
        var client = users.create("Gamification Client", "gamification-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "CLIENT");
        var trainer = users.create("Gamification Trainer", "gamification-trainer-" + UUID.randomUUID()
                + "@example.test", null, "test-hash", "TRAINER");

        long classId = jdbc.queryForObject("""
                INSERT INTO classes
                    (name, type, trainer_id, start_time, duration_min, room, capacity, available_seats)
                VALUES ('Gamification test class', 'Yoga', ?, ?, 45, 'Test room', 8, 8)
                RETURNING id
                """, Long.class, trainer.id(), OffsetDateTime.now(ZoneOffset.UTC).plusDays(1));
        long bookingId = jdbc.queryForObject("""
                INSERT INTO bookings (user_id, class_id, status)
                VALUES (?, ?, 'ATTENDED')
                RETURNING id
                """, Long.class, client.id(), classId);
        long workoutId = jdbc.queryForObject("""
                INSERT INTO workout_sessions (user_id, started_at, duration_min, status)
                VALUES (?, ?, 40, 'COMPLETED')
                RETURNING id
                """, Long.class, client.id(), OffsetDateTime.now(ZoneOffset.UTC));

        jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, booking_id)
                VALUES (?, 10, 'CLASS_ATTENDANCE', ?)
                """, client.id(), bookingId);
        jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, workout_session_id)
                VALUES (?, 25, 'WORKOUT_COMPLETED', ?)
                """, client.id(), workoutId);
        jdbc.update("""
                INSERT INTO user_streaks
                    (user_id, streak_type, current_count, best_count, started_on, last_activity_on,
                     last_workout_session_id)
                VALUES (?, 'WORKOUT', 3, 5, CURRENT_DATE - 2, CURRENT_DATE, ?)
                """, client.id(), workoutId);
        long badgeId = jdbc.queryForObject("""
                INSERT INTO badges (code, name, description)
                VALUES ('FIRST_WORKOUT_TEST', 'First workout', 'Completed a first workout')
                RETURNING id
                """, Long.class);
        jdbc.update("""
                INSERT INTO user_badges (user_id, badge_id, workout_session_id)
                VALUES (?, ?, ?)
                """, client.id(), badgeId, workoutId);

        assertEquals(35, jdbc.queryForObject("""
                SELECT SUM(points) FROM user_point_transactions WHERE user_id = ?
                """, Integer.class, client.id()));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM user_streaks
                WHERE user_id = ? AND streak_type = 'WORKOUT' AND last_workout_session_id = ?
                """, Integer.class, client.id(), workoutId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM user_badges
                WHERE user_id = ? AND badge_id = ? AND workout_session_id = ?
                """, Integer.class, client.id(), badgeId, workoutId));
    }

    @Test
    @Transactional
    void pointsCannotBeLinkedToAnotherUsersBooking() {
        var client = users.create("Points Client", "points-client-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "CLIENT");
        var otherClient = users.create("Other Points Client", "other-points-" + UUID.randomUUID()
                + "@example.test", null, "test-hash", "CLIENT");
        var trainer = users.create("Points Trainer", "points-trainer-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "TRAINER");
        long classId = jdbc.queryForObject("""
                INSERT INTO classes
                    (name, type, trainer_id, start_time, duration_min, room, capacity, available_seats)
                VALUES ('Points test class', 'Yoga', ?, ?, 45, 'Test room', 8, 8)
                RETURNING id
                """, Long.class, trainer.id(), OffsetDateTime.now(ZoneOffset.UTC).plusDays(1));
        long otherBookingId = jdbc.queryForObject("""
                INSERT INTO bookings (user_id, class_id, status)
                VALUES (?, ?, 'ATTENDED')
                RETURNING id
                """, Long.class, otherClient.id(), classId);

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, booking_id)
                VALUES (?, 10, 'CLASS_ATTENDANCE', ?)
                """, client.id(), otherBookingId));
    }

    @Test
    @Transactional
    void pointsCannotBeAwardedTwiceForSameBooking() {
        var client = users.create("Repeat Booking Client", "repeat-booking-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "CLIENT");
        var trainer = users.create("Repeat Trainer", "repeat-trainer-" + UUID.randomUUID()
                + "@example.test", null, "test-hash", "TRAINER");
        long classId = jdbc.queryForObject("""
                INSERT INTO classes
                    (name, type, trainer_id, start_time, duration_min, room, capacity, available_seats)
                VALUES ('Repeat test class', 'Yoga', ?, ?, 45, 'Test room', 8, 8)
                RETURNING id
                """, Long.class, trainer.id(), OffsetDateTime.now(ZoneOffset.UTC).plusDays(1));
        long bookingId = jdbc.queryForObject("""
                INSERT INTO bookings (user_id, class_id, status)
                VALUES (?, ?, 'ATTENDED')
                RETURNING id
                """, Long.class, client.id(), classId);

        jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, booking_id)
                VALUES (?, 10, 'CLASS_ATTENDANCE', ?)
                """, client.id(), bookingId);

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, booking_id)
                VALUES (?, 10, 'CLASS_ATTENDANCE', ?)
                """, client.id(), bookingId));
    }

    @Test
    @Transactional
    void pointsCannotBeAwardedTwiceForSameWorkout() {
        var client = users.create("Repeat Workout Client",
                "repeat-workout-" + UUID.randomUUID() + "@example.test",
                null, "test-hash", "CLIENT");
        long workoutId = jdbc.queryForObject("""
                INSERT INTO workout_sessions (user_id, started_at, duration_min, status)
                VALUES (?, ?, 40, 'COMPLETED')
                RETURNING id
                """, Long.class, client.id(), OffsetDateTime.now(ZoneOffset.UTC));

        jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, workout_session_id)
                VALUES (?, 25, 'WORKOUT_COMPLETED', ?)
                """, client.id(), workoutId);

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO user_point_transactions (user_id, points, reason, workout_session_id)
                VALUES (?, 25, 'WORKOUT_COMPLETED', ?)
                """, client.id(), workoutId));
    }

}
