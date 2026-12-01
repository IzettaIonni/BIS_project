package kz.gymbooking.assistant;

import kz.gymbooking.domain.MessageRole;

/** A stored message of the conversation as sent to the model. */
public record LlmTurn(MessageRole role, String text) {
}
