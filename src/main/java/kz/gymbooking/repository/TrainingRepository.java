package kz.gymbooking.repository;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import kz.gymbooking.dto.ExerciseMuscleGroupResponse;
import kz.gymbooking.dto.ExerciseResponse;
import kz.gymbooking.dto.ExerciseUpdate;
import kz.gymbooking.dto.MuscleGroupResponse;
import kz.gymbooking.dto.TrainingChartPoint;
import kz.gymbooking.dto.UserTrainingContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class TrainingRepository {

    private final JdbcTemplate jdbc;

    public TrainingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<MuscleGroupResponse> findMuscleGroups() {
        return jdbc.query("""
                SELECT id, name, description
                FROM muscle_groups
                ORDER BY name
                """, (rs, rowNum) -> new MuscleGroupResponse(
                rs.getLong("id"), rs.getString("name"), rs.getString("description")));
    }

    public List<ExerciseResponse> findExercises(Long muscleGroupId) {
        StringBuilder sql = new StringBuilder("""
                SELECT exercises.id, exercises.name, exercises.description,
                       muscle_groups.id AS muscle_group_id, muscle_groups.name AS muscle_group,
                       exercise_muscle_groups.role AS muscle_group_role
                FROM exercises
                JOIN exercise_muscle_groups ON exercise_muscle_groups.exercise_id = exercises.id
                JOIN muscle_groups ON muscle_groups.id = exercise_muscle_groups.muscle_group_id
                """);
        List<Object> args = new ArrayList<>();
        if (muscleGroupId != null) {
            sql.append("""
                     WHERE EXISTS (
                         SELECT 1
                         FROM exercise_muscle_groups matching_group
                         WHERE matching_group.exercise_id = exercises.id
                           AND matching_group.muscle_group_id = ?
                     )
                    """);
            args.add(muscleGroupId);
        }
        sql.append(" ORDER BY exercises.name, muscle_groups.name");

        List<ExerciseRow> rows = jdbc.query(sql.toString(), (rs, rowNum) -> new ExerciseRow(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getLong("muscle_group_id"),
                rs.getString("muscle_group"),
                rs.getString("muscle_group_role")), args.toArray());
        Map<Long, ExerciseBuilder> exercises = new LinkedHashMap<>();
        for (ExerciseRow row : rows) {
            ExerciseBuilder exercise = exercises.computeIfAbsent(row.id(), ignored ->
                    new ExerciseBuilder(row.id(), row.name(), row.description()));
            exercise.muscleGroups.add(new ExerciseMuscleGroupResponse(
                    row.muscleGroupId(), row.muscleGroup(), row.role()));
        }

        return exercises.values().stream()
                .map(exercise -> new ExerciseResponse(
                        exercise.id, exercise.name, exercise.description, List.copyOf(exercise.muscleGroups)))
                .toList();
    }

    public boolean exerciseExists(long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM exercises WHERE id = ?)", Boolean.class, id));
    }

    /** Replaces the name, description and muscle groups; the caller validates the input and runs the transaction. */
    public void updateExercise(long id, String name, String description,
                               List<ExerciseUpdate.MuscleGroupRole> muscleGroups) {
        jdbc.update("UPDATE exercises SET name = ?, description = ? WHERE id = ?", name, description, id);
        jdbc.update("DELETE FROM exercise_muscle_groups WHERE exercise_id = ?", id);
        for (ExerciseUpdate.MuscleGroupRole g : muscleGroups) {
            jdbc.update("INSERT INTO exercise_muscle_groups (exercise_id, muscle_group_id, role) VALUES (?, ?, ?)",
                    id, g.muscleGroupId(), g.role());
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<UserTrainingContext> findUserTrainingContext(long userId) {
        if (userId <= 0) {
            throw new IllegalArgumentException("userId must be positive");
        }
        Boolean userExists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM users WHERE id = ?)", Boolean.class, userId);
        if (!Boolean.TRUE.equals(userExists)) {
            return Optional.empty();
        }

        Map<Long, PlanBuilder> plans = new LinkedHashMap<>();
        jdbc.query("""
                SELECT plans.id, plans.created_by_user_id, plans.name, plans.description, plans.created_at,
                       plan_exercises.position, plan_exercises.exercise_id,
                       exercises.name AS exercise_name, plan_exercises.target_sets,
                       plan_exercises.target_reps, plan_exercises.target_weight_kg
                FROM workout_plans plans
                LEFT JOIN workout_plan_exercises plan_exercises ON plan_exercises.plan_id = plans.id
                LEFT JOIN exercises ON exercises.id = plan_exercises.exercise_id
                WHERE plans.user_id = ?
                ORDER BY plans.created_at DESC, plans.id DESC, plan_exercises.position
                """, rs -> {
            long planId = rs.getLong("id");
            long createdByUserId = rs.getLong("created_by_user_id");
            String name = rs.getString("name");
            String description = rs.getString("description");
            OffsetDateTime createdAt = rs.getObject("created_at", OffsetDateTime.class);
            PlanBuilder plan = plans.computeIfAbsent(planId, ignored ->
                    new PlanBuilder(planId, createdByUserId, name, description, createdAt));
            Long exerciseId = rs.getObject("exercise_id", Long.class);
            if (exerciseId != null) {
                plan.exercises.add(new UserTrainingContext.PlannedExercise(
                        rs.getInt("position"),
                        exerciseId,
                        rs.getString("exercise_name"),
                        rs.getInt("target_sets"),
                        rs.getInt("target_reps"),
                        rs.getBigDecimal("target_weight_kg")));
            }
        }, userId);

        Map<Long, SessionBuilder> sessions = new LinkedHashMap<>();
        jdbc.query("""
                SELECT sessions.id, sessions.plan_id, sessions.started_at, sessions.duration_min,
                       sessions.status, sessions.completed_at, sessions.notes,
                       workout_exercises.exercise_id, exercises.name AS exercise_name,
                       workout_exercises.sets_count, workout_exercises.reps_per_set,
                       workout_exercises.weight_kg
                FROM workout_sessions sessions
                LEFT JOIN workout_exercises ON workout_exercises.workout_id = sessions.id
                LEFT JOIN exercises ON exercises.id = workout_exercises.exercise_id
                WHERE sessions.user_id = ?
                ORDER BY sessions.started_at DESC, sessions.id DESC, workout_exercises.exercise_id
                """, rs -> {
            long sessionId = rs.getLong("id");
            Long planId = rs.getObject("plan_id", Long.class);
            OffsetDateTime startedAt = rs.getObject("started_at", OffsetDateTime.class);
            int durationMin = rs.getInt("duration_min");
            String status = rs.getString("status");
            OffsetDateTime completedAt = rs.getObject("completed_at", OffsetDateTime.class);
            String notes = rs.getString("notes");
            SessionBuilder session = sessions.computeIfAbsent(sessionId, ignored ->
                    new SessionBuilder(
                            sessionId, planId, startedAt, durationMin, status, completedAt, notes));
            Long exerciseId = rs.getObject("exercise_id", Long.class);
            if (exerciseId != null) {
                session.exercises.add(new UserTrainingContext.CompletedExercise(
                        exerciseId,
                        rs.getString("exercise_name"),
                        rs.getInt("sets_count"),
                        rs.getInt("reps_per_set"),
                        rs.getBigDecimal("weight_kg")));
            }
        }, userId);

        return Optional.of(new UserTrainingContext(
                userId,
                plans.values().stream().map(PlanBuilder::build).toList(),
                sessions.values().stream().map(SessionBuilder::build).toList()));
    }

    public List<TrainingChartPoint> findDemoChart(OffsetDateTime from, OffsetDateTime to, String interval) {
        return jdbc.query("""
                SELECT date_trunc(?, workouts.started_at AT TIME ZONE 'UTC')::date AS period_start,
                       muscle_groups.id AS muscle_group_id,
                       muscle_groups.name AS muscle_group,
                       COUNT(DISTINCT workouts.id) AS workout_count,
                       SUM(workout_exercises.sets_count) AS total_sets,
                       SUM(workout_exercises.sets_count * workout_exercises.reps_per_set) AS total_reps,
                       SUM(workout_exercises.sets_count * workout_exercises.reps_per_set
                           * COALESCE(workout_exercises.weight_kg, 0)) AS total_volume_kg
                FROM workout_sessions workouts
                JOIN users ON users.id = workouts.user_id
                JOIN workout_exercises ON workout_exercises.workout_id = workouts.id
                JOIN exercise_muscle_groups
                    ON exercise_muscle_groups.exercise_id = workout_exercises.exercise_id
                JOIN muscle_groups ON muscle_groups.id = exercise_muscle_groups.muscle_group_id
                WHERE users.email = 'demo-chart@gym.local'
                  AND workouts.status = 'COMPLETED'
                  AND workouts.started_at >= ?
                  AND workouts.started_at < ?
                GROUP BY 1, muscle_groups.id, muscle_groups.name
                ORDER BY period_start, muscle_groups.name
                """, (rs, rowNum) -> new TrainingChartPoint(
                rs.getObject("period_start", java.time.LocalDate.class),
                rs.getLong("muscle_group_id"),
                rs.getString("muscle_group"),
                rs.getLong("workout_count"),
                rs.getLong("total_sets"),
                rs.getLong("total_reps"),
                rs.getBigDecimal("total_volume_kg")),
                interval, from, to);
    }

    private record ExerciseRow(
            long id, String name, String description, long muscleGroupId, String muscleGroup, String role) {
    }

    private static final class PlanBuilder {
        private final long id;
        private final long createdByUserId;
        private final String name;
        private final String description;
        private final OffsetDateTime createdAt;
        private final List<UserTrainingContext.PlannedExercise> exercises = new ArrayList<>();

        private PlanBuilder(long id, long createdByUserId, String name, String description, OffsetDateTime createdAt) {
            this.id = id;
            this.createdByUserId = createdByUserId;
            this.name = name;
            this.description = description;
            this.createdAt = createdAt;
        }

        private UserTrainingContext.WorkoutPlan build() {
            return new UserTrainingContext.WorkoutPlan(
                    id, createdByUserId, name, description, createdAt, exercises);
        }
    }

    private static final class SessionBuilder {
        private final long id;
        private final Long planId;
        private final OffsetDateTime startedAt;
        private final int durationMin;
        private final String status;
        private final OffsetDateTime completedAt;
        private final String notes;
        private final List<UserTrainingContext.CompletedExercise> exercises = new ArrayList<>();

        private SessionBuilder(
                long id,
                Long planId,
                OffsetDateTime startedAt,
                int durationMin,
                String status,
                OffsetDateTime completedAt,
                String notes) {
            this.id = id;
            this.planId = planId;
            this.startedAt = startedAt;
            this.durationMin = durationMin;
            this.status = status;
            this.completedAt = completedAt;
            this.notes = notes;
        }

        private UserTrainingContext.WorkoutSession build() {
            return new UserTrainingContext.WorkoutSession(
                    id, planId, startedAt, durationMin, status, completedAt, notes, exercises);
        }
    }

    private static final class ExerciseBuilder {
        private final long id;
        private final String name;
        private final String description;
        private final List<ExerciseMuscleGroupResponse> muscleGroups = new ArrayList<>();

        private ExerciseBuilder(long id, String name, String description) {
            this.id = id;
            this.name = name;
            this.description = description;
        }
    }
}
