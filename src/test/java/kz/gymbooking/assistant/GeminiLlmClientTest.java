package kz.gymbooking.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import kz.gymbooking.domain.MessageRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GeminiLlmClientTest {

    private static final String OK_BODY = """
            {"candidates":[{"content":{"role":"model","parts":[
               {"text":"thinking...","thought":true},{"text":"Привет, "},{"text":"это ответ"}]},
             "finishReason":"STOP"}]}""";
    private static final String BLOCKED_BODY = """
            {"promptFeedback":{"blockReason":"SAFETY"}}""";
    private static final String SAFETY_BODY = """
            {"candidates":[{"finishReason":"SAFETY"}]}""";

    private HttpServer server;
    private final List<String> bodies = new CopyOnWriteArrayList<>();
    private final List<String> paths = new CopyOnWriteArrayList<>();
    private final List<String> keyHeaders = new CopyOnWriteArrayList<>();
    private final AtomicInteger requests = new AtomicInteger();
    private volatile int status = 200;
    private volatile String responseBody = OK_BODY;
    private volatile long delayMs = 0;

    @BeforeEach
    void startStub() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        // several threads, so a retry is served while the first slow request still sleeps
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
    }

    @AfterEach
    void stopStub() {
        server.stop(0);
    }

    private void handle(HttpExchange ex) throws IOException {
        requests.incrementAndGet();
        paths.add(ex.getRequestURI().toString());
        bodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        keyHeaders.add(ex.getRequestHeaders().getFirst("x-goog-api-key"));
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        byte[] out = responseBody.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        try {
            ex.sendResponseHeaders(status, out.length);
            ex.getResponseBody().write(out);
        } catch (IOException ignored) {
            // client gave up
        } finally {
            ex.close();
        }
    }

    private AssistantProperties props(String key, Duration timeout) {
        AssistantProperties p = new AssistantProperties();
        p.setTimeout(timeout);
        p.setMaxRetries(1);
        p.getGemini().setApiKey(key);
        p.getGemini().setModel("gemini-flash-latest");
        p.getGemini().setMaxTokens(4096);
        p.getGemini().setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        return p;
    }

    private LlmRequest request() {
        return new LlmRequest("SYSTEM-PROMPT-TEXT", "CONTEXT-BLOCK",
                List.of(new LlmTurn(MessageRole.USER, "earlier question"),
                        new LlmTurn(MessageRole.ASSISTANT, "earlier answer")),
                "QUESTION-TEXT");
    }

    @Test
    void success_returnsTextWithoutThoughts_andSendsPromptHistoryAndKeyHeader() {
        GeminiLlmClient client = new GeminiLlmClient(props("g-test-key", Duration.ofSeconds(5)));

        String reply = client.complete(request());

        assertThat(reply).isEqualTo("Привет, это ответ");
        assertThat(paths.get(0)).isEqualTo("/v1beta/models/gemini-flash-latest:generateContent");
        assertThat(keyHeaders.get(0)).isEqualTo("g-test-key");
        String body = bodies.get(0);
        assertThat(body).contains("SYSTEM-PROMPT-TEXT").contains("CONTEXT-BLOCK").contains("QUESTION-TEXT")
                .contains("\"role\":\"model\"").contains("earlier answer")
                .contains("\"maxOutputTokens\":4096")
                .doesNotContain("g-test-key");
    }

    @Test
    void notConfigured_withoutKey() {
        GeminiLlmClient client = new GeminiLlmClient(props(" ", Duration.ofSeconds(5)));

        assertThat(client.isConfigured()).isFalse();
        assertThatThrownBy(() -> client.complete(request())).isInstanceOf(LlmUnavailableException.class);
        assertThat(requests.get()).isZero();
    }

    @Test
    void blockedPrompt_throwsLlmUnavailable() {
        responseBody = BLOCKED_BODY;
        GeminiLlmClient client = new GeminiLlmClient(props("g-test-key", Duration.ofSeconds(5)));

        assertThatThrownBy(() -> client.complete(request())).isInstanceOf(LlmUnavailableException.class);
    }

    @Test
    void safetyStopWithoutText_throwsLlmUnavailable() {
        responseBody = SAFETY_BODY;
        GeminiLlmClient client = new GeminiLlmClient(props("g-test-key", Duration.ofSeconds(5)));

        assertThatThrownBy(() -> client.complete(request())).isInstanceOf(LlmUnavailableException.class);
    }

    @Test
    void rateLimited_retriedOnce_thenThrowsWithoutKey() {
        status = 429;
        responseBody = "{\"error\":{\"code\":429,\"message\":\"quota\",\"status\":\"RESOURCE_EXHAUSTED\"}}";
        GeminiLlmClient client = new GeminiLlmClient(props("g-secret-key", Duration.ofSeconds(5)));

        assertThatThrownBy(() -> client.complete(request()))
                .isInstanceOf(LlmUnavailableException.class)
                .hasMessageNotContaining("g-secret-key");
        assertThat(requests.get()).isEqualTo(2);
    }

    @Test
    void badRequest_notRetried() {
        status = 400;
        responseBody = "{\"error\":{\"code\":400}}";
        GeminiLlmClient client = new GeminiLlmClient(props("g-test-key", Duration.ofSeconds(5)));

        assertThatThrownBy(() -> client.complete(request())).isInstanceOf(LlmUnavailableException.class);
        assertThat(requests.get()).isEqualTo(1);
    }

    @Test
    void unsupportedRegion_messageNamesGoogleCodeOnly() {
        status = 400;
        responseBody = "{\"error\":{\"code\":400,\"message\":\"User location is not supported for the API use.\","
                + "\"status\":\"FAILED_PRECONDITION\"}}";
        GeminiLlmClient client = new GeminiLlmClient(props("g-test-key", Duration.ofSeconds(5)));

        assertThatThrownBy(() -> client.complete(request()))
                .isInstanceOf(LlmUnavailableException.class)
                .hasMessage("The model call failed with HTTP 400 FAILED_PRECONDITION");
    }

    @Test
    void slowResponse_timesOut() {
        delayMs = 3000;
        GeminiLlmClient client = new GeminiLlmClient(props("g-test-key", Duration.ofSeconds(1)));

        long start = System.nanoTime();
        assertThatThrownBy(() -> client.complete(request())).isInstanceOf(LlmUnavailableException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
        assertThat(requests.get()).isEqualTo(2);
    }

    @Test
    void geminiTimeout_overridesCommonTimeout() {
        delayMs = 3000;
        AssistantProperties p = props("g-test-key", Duration.ofSeconds(30));
        p.setMaxRetries(0);
        p.getGemini().setTimeout(Duration.ofSeconds(1));
        GeminiLlmClient client = new GeminiLlmClient(p);

        long start = System.nanoTime();
        assertThatThrownBy(() -> client.complete(request())).isInstanceOf(LlmUnavailableException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
    }

    @Test
    void interfaceLanguage_namesTheUiLanguage() {
        assertThat(AssistantService.interfaceLanguage(ReplyLanguage.EN)).isEqualTo("Язык интерфейса: English");
        assertThat(AssistantService.interfaceLanguage(null)).isEqualTo("Язык интерфейса: Russian");
    }

    @Test
    void providerSwitch() {
        AssistantProperties p = props("", Duration.ofSeconds(5));
        p.setProvider("auto");
        assertThat(AssistantConfig.useGemini(p)).isFalse();
        p.getGemini().setApiKey("g-key");
        assertThat(AssistantConfig.useGemini(p)).isTrue();
        p.setProvider("claude");
        assertThat(AssistantConfig.useGemini(p)).isFalse();
        p.setProvider("gemini");
        p.getGemini().setApiKey("");
        assertThat(AssistantConfig.useGemini(p)).isTrue();
    }
}
