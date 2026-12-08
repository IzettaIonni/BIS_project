package kz.gymbooking.dto;

import kz.gymbooking.domain.ReplySource;

public record AssistantReplyResponse(AssistantMessageResponse reply, ReplySource source) {
}
