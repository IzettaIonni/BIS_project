package kz.gymbooking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssistantMessageRequest(@NotBlank @Size(max = 1000) String text) {
}
