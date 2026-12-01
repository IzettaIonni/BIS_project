package kz.gymbooking.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import kz.gymbooking.domain.AssistantMessage;
import kz.gymbooking.domain.MessageRole;
import kz.gymbooking.domain.ReplySource;

/** {@code source} is set on ASSISTANT messages only and omitted otherwise. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AssistantMessageResponse(Long id, MessageRole role, String text, ReplySource source,
                                       Instant createdAt) {

    public static AssistantMessageResponse of(AssistantMessage m) {
        return new AssistantMessageResponse(m.getId(), m.getRole(), m.getText(), m.getSource(), m.getCreatedAt());
    }
}
