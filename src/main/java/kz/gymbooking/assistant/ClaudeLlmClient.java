package kz.gymbooking.assistant;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import kz.gymbooking.domain.MessageRole;

/**
 * {@link LlmClient} backed by the Anthropic Messages API. The API key is only handed to the SDK: it is never
 * logged and never put into an exception message, and neither are the prompt or the reply.
 */
public class ClaudeLlmClient implements LlmClient {

    private static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";

    private final AssistantProperties props;
    private final AnthropicClient client;

    public ClaudeLlmClient(AssistantProperties props) {
        this.props = props;
        this.client = isConfigured()
                ? AnthropicOkHttpClient.builder()
                        .apiKey(props.getApiKey())
                        .putHeader("x-api-key", props.getApiKey())
                        .baseUrl(props.getBaseUrl())
                        .timeout(props.getTimeout())
                        .maxRetries(props.getMaxRetries())
                        .build()
                : null;
    }

    @Override
    public boolean isConfigured() {
        return props.getApiKey() != null && !props.getApiKey().isBlank();
    }

    @Override
    public String complete(LlmRequest request) {
        if (!isConfigured()) {
            throw new LlmUnavailableException("The assistant model is not configured");
        }
        Message message;
        try {
            message = client.messages().create(toParams(request));
        } catch (AnthropicException e) {
            // The SDK's messages do not carry the key; the cause is kept for diagnostics only.
            throw new LlmUnavailableException("The model call failed: " + e.getClass().getSimpleName(), e);
        }
        if (message.stopReason().filter(StopReason.REFUSAL::equals).isPresent()) {
            throw new LlmUnavailableException("The model refused to answer");
        }
        String text = message.content().stream()
                .flatMap(block -> block.text().stream())
                .map(block -> block.text())
                .reduce("", String::concat);
        if (text.isBlank()) {
            throw new LlmUnavailableException("The model returned an empty reply");
        }
        return text;
    }

    private MessageCreateParams toParams(LlmRequest request) {
        MessageCreateParams.Builder builder = MessageCreateParams.builder()
                .model(props.getModel())
                .maxTokens((long) props.getMaxTokens())
                .system(request.system())
                .outputConfig(OutputConfig.builder()
                        .effort(OutputConfig.Effort.of(props.getEffort().toLowerCase()))
                        .build())
                // Server-side refusal fallback.
                .putAdditionalHeader("anthropic-beta", FALLBACK_BETA)
                .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"));
        for (LlmTurn turn : request.history()) {
            if (turn.role() == MessageRole.USER) {
                builder.addUserMessage(turn.text());
            } else {
                builder.addAssistantMessage(turn.text());
            }
        }
        builder.addUserMessage(request.context() + "\n\n" + request.question());
        return builder.build();
    }
}
