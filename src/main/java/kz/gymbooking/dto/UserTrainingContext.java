package kz.gymbooking.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record UserTrainingContext(
        long userId,
        List<WorkoutPlan> plans,
        List<WorkoutSession> sessions) {

    public UserTrainingContext {
        plans = List.copyOf(plans);
        sessions = List.copyOf(sessions);
    }

    public record WorkoutPlan(
            long id,
            long createdByUserId,
            String name,
            String description,
            OffsetDateTime createdAt,
            List<PlannedExercise> exercises) {

        public WorkoutPlan {
            exercises = List.copyOf(exercises);
        }
    }

    public record PlannedExercise(
            int position,
            long exerciseId,
            String exerciseName,
            int targetSets,
            int targetReps,
            BigDecimal targetWeightKg) {
    }

    public record WorkoutSession(
            long id,
            Long planId,
            OffsetDateTime startedAt,
            int durationMin,
            String status,
            OffsetDateTime completedAt,
            String notes,
            List<CompletedExercise> exercises) {

        public WorkoutSession {
            exercises = List.copyOf(exercises);
        }
    }

    public record CompletedExercise(
            long exerciseId,
            String exerciseName,
            int setsCount,
            int repsPerSet,
            BigDecimal weightKg) {
    }
}
