package kz.gymbooking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** lang: UI language (EN, RU or KZ) for the rule-based reply; optional, Russian by default. */
public record AssistantMessageRequest(@NotBlank @Size(max = 1000) String text, @Size(max = 5) String lang) {
}
