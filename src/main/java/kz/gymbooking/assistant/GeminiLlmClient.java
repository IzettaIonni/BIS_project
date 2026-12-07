package kz.gymbooking.assistant;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import kz.gymbooking.domain.MessageRole;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * {@link LlmClient} backed by the Google Gemini {@code generateContent} REST endpoint (the free tier is enough for
 * the demo). The key goes only into the {@code x-goog-api-key} header: it is never logged, never put into a URL and
 * never put into an exception message, and neither are the prompt or the reply.
 */
public class GeminiLlmClient implements LlmClient {

    private final AssistantProperties.Gemini props;
    private final int maxRetries;
    private final Duration timeout;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper();

    public GeminiLlmClient(AssistantProperties props) {
        this.props = props.getGemini();
        this.maxRetries = Math.max(0, props.getMaxRetries());
        this.http = HttpClient.newBuilder().connectTimeout(props.getTimeout()).build();
        this.timeout = this.props.getTimeout() != null ? this.props.getTimeout() : props.getTimeout();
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
        HttpRequest httpRequest = HttpRequest.newBuilder(endpoint())
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", props.getApiKey())
                .POST(HttpRequest.BodyPublishers.ofString(body(request), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = send(httpRequest);
        return replyText(response.body());
    }

    private URI endpoint() {
        String base = props.getBaseUrl().endsWith("/")
                ? props.getBaseUrl().substring(0, props.getBaseUrl().length() - 1)
                : props.getBaseUrl();
        return URI.create(base + "/v1beta/models/" + props.getModel() + ":generateContent");
    }

    /**
     * Retries timeouts, 429 and 5xx up to {@code maxRetries} times: on the free tier a call sometimes hangs or hits
     * "high demand", and a second call usually goes through.
     */
    private HttpResponse<String> send(HttpRequest request) {
        for (int attempt = 0; ; attempt++) {
            HttpResponse<String> response;
            try {
                response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            } catch (HttpTimeoutException e) {
                if (attempt >= maxRetries) {
                    throw new LlmUnavailableException("The model call timed out", e);
                }
                continue;
            } catch (IOException e) {
                throw new LlmUnavailableException("The model call failed: " + e.getClass().getSimpleName(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new LlmUnavailableException("The model call was interrupted", e);
            }
            int status = response.statusCode();
            if (status == 200) {
                return response;
            }
            boolean retryable = status == 429 || status >= 500;
            if (!retryable || attempt >= maxRetries) {
                // Only the status and Google's error code (e.g. FAILED_PRECONDITION for an unsupported
                // region): the error text may echo parts of the request.
                throw new LlmUnavailableException("The model call failed with HTTP " + status
                        + errorCode(response.body()));
            }
        }
    }

    private String errorCode(String responseBody) {
        try {
            String code = json.readTree(responseBody).path("error").path("status").asString("");
            return code.matches("[A-Z_]{1,40}") ? " " + code : "";
        } catch (JacksonException e) {
            return "";
        }
    }

    private String body(LlmRequest request) {
        List<Map<String, Object>> contents = new ArrayList<>();
        for (LlmTurn turn : request.history()) {
            contents.add(content(turn.role() == MessageRole.USER ? "user" : "model", turn.text()));
        }
        contents.add(content("user", request.context() + "\n\n" + request.question()));
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", request.system()))),
                "contents", contents,
                "generationConfig", Map.of("maxOutputTokens", props.getMaxTokens(), "temperature", 0.4));
        return json.writeValueAsString(body);
    }

    private static Map<String, Object> content(String role, String text) {
        return Map.of("role", role, "parts", List.of(Map.of("text", text)));
    }

    private String replyText(String responseBody) {
        JsonNode root;
        try {
            root = json.readTree(responseBody);
        } catch (JacksonException e) {
            throw new LlmUnavailableException("The model returned an unreadable reply");
        }
        if (root.path("promptFeedback").hasNonNull("blockReason")) {
            throw new LlmUnavailableException("The model refused to answer");
        }
        JsonNode candidate = root.path("candidates").path(0);
        String finish = candidate.path("finishReason").asString("");
        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            // Thought summaries are not part of the answer.
            if (!part.path("thought").asBoolean(false)) {
                text.append(part.path("text").asString(""));
            }
        }
        if (text.isEmpty() && !"STOP".equals(finish) && !"MAX_TOKENS".equals(finish)) {
            throw new LlmUnavailableException("The model refused to answer");
        }
        if (text.toString().isBlank()) {
            throw new LlmUnavailableException("The model returned an empty reply");
        }
        return text.toString();
    }
}
