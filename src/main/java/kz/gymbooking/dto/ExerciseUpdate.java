package kz.gymbooking.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Full replacement of an exercise: name, description and its muscle groups with their roles. */
public record ExerciseUpdate(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 1000) String description,
        @NotEmpty @Size(max = 10) List<@Valid @NotNull MuscleGroupRole> muscleGroups) {

    public record MuscleGroupRole(
            @NotNull Long muscleGroupId,
            @NotNull @Pattern(regexp = "PRIMARY|SECONDARY") String role) {
    }
}
