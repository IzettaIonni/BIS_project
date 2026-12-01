package kz.gymbooking.assistant;

import java.util.List;

/**
 * One model call: the system prompt, the caller's context block (data, not instructions), earlier turns oldest
 * first (without the current question) and the current question.
 */
public record LlmRequest(String system, String context, List<LlmTurn> history, String question) {

    public LlmRequest {
        history = List.copyOf(history);
    }
}
