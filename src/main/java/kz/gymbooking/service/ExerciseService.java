package kz.gymbooking.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import kz.gymbooking.dto.ExerciseResponse;
import kz.gymbooking.dto.ExerciseUpdate;
import kz.gymbooking.dto.MuscleGroupResponse;
import kz.gymbooking.error.ApiException;
import kz.gymbooking.repository.TrainingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Editing the exercise catalog (ADMIN). */
@Service
public class ExerciseService {

    private final TrainingRepository training;

    public ExerciseService(TrainingRepository training) {
        this.training = training;
    }

    @Transactional
    public ExerciseResponse update(long id, ExerciseUpdate req) {
        if (!training.exerciseExists(id)) {
            throw ApiException.notFound("Exercise");
        }
        Set<Long> known = new HashSet<>(training.findMuscleGroups().stream().map(MuscleGroupResponse::id).toList());
        Set<Long> seen = new HashSet<>();
        boolean primary = false;
        for (ExerciseUpdate.MuscleGroupRole g : req.muscleGroups()) {
            if (!known.contains(g.muscleGroupId())) {
                throw ApiException.validation("muscleGroups", "Muscle group does not exist");
            }
            if (!seen.add(g.muscleGroupId())) {
                throw ApiException.validation("muscleGroups", "Each muscle group may be listed once");
            }
            primary |= "PRIMARY".equals(g.role());
        }
        if (!primary) {
            throw ApiException.validation("muscleGroups", "At least one muscle group must be PRIMARY");
        }
        String description = req.description() == null || req.description().isBlank()
                ? null : req.description().strip();
        training.updateExercise(id, req.name().strip(), description, req.muscleGroups());
        List<ExerciseResponse> all = training.findExercises(null);
        return all.stream().filter(e -> e.id() == id).findFirst()
                .orElseThrow(() -> ApiException.notFound("Exercise"));
    }
}
