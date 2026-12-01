//package kz.gymbooking.assistant;
//
//import static org.assertj.core.api.Assertions.assertThat;
//import static org.assertj.core.api.Assertions.assertThatThrownBy;
//
//import java.io.IOException;
//import java.net.InetSocketAddress;
//import java.nio.charset.StandardCharsets;
//import java.time.Duration;
//import java.util.List;
//import java.util.concurrent.CopyOnWriteArrayList;
//import java.util.concurrent.atomic.AtomicInteger;
//
//import com.sun.net.httpserver.HttpExchange;
//import com.sun.net.httpserver.HttpServer;
//import kz.gymbooking.domain.MessageRole;
//import org.junit.jupiter.api.AfterEach;
//import org.junit.jupiter.api.BeforeEach;
//import org.junit.jupiter.api.Test;
//
//class ClaudeLlmClientTest {
//
//    private static final String OK_BODY = """
//            {"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-5",
//             "content":[{"type":"text","text":"Привет, "},{"type":"text","text":"это ответ"}],
//             "stop_reason":"end_turn","stop_sequence":null,
//             "usage":{"input_tokens":10,"output_tokens":5}}""";
//    private static final String REFUSAL_BODY = """
//            {"id":"msg_2","type":"message","role":"assistant","model":"claude-opus-5-5",
//             "content":[],"stop_reason":"refusal","stop_sequence":null,
//             "usage":{"input_tokens":10,"output_tokens":0}}""";
//
//    private HttpServer server;
//    private final List<String> bodies = new CopyOnWriteArrayList<>();
//    private final List<String> keyHeaders = new CopyOnWriteArrayList<>();
//    private final List<String> betaHeaders = new CopyOnWriteArrayList<>();
//    private final AtomicInteger requests = new AtomicInteger();
//    private volatile int status = 200;
//    private volatile String responseBody = OK_BODY;
//    private volatile long delayMs = 0;
//
//    @BeforeEach
//    void startStub() throws IOException {
//        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
//        server.createContext("/", this::handle);
//        server.start();
//    }
//
//    @AfterEach
//    void stopStub() {
//        server.stop(0);
//    }
//
//    private void handle(HttpExchange ex) throws IOException {
//        requests.incrementAndGet();
//        bodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
//        keyHeaders.add(ex.getRequestHeaders().getFirst("x-api-key"));
//        betaHeaders.add(ex.getRequestHeaders().getFirst("anthropic-beta"));
//        try {
//            Thread.sleep(delayMs);
//        } catch (InterruptedException ignored) {
//            Thread.currentThread().interrupt();
//        }
//        byte[] out = responseBody.getBytes(StandardCharsets.UTF_8);
//        ex.getResponseHeaders().add("Content-Type", "application/json");
//        try {
//            ex.sendResponseHeaders(status, out.length);
//            ex.getResponseBody().write(out);
//        } catch (IOException ignored) {
//            // client gave up
//        } finally {
//            ex.close();
//        }
//    }
//
//    private AssistantProperties props(String key, Duration timeout) {
//        AssistantProperties p = new AssistantProperties();
//        p.setApiKey(key);
//        p.setModel("claude-opus-5-5");
//        p.setMaxTokens(1024);
//        p.setEffort("low");
//        p.setTimeout(timeout);
//        p.setMaxRetries(1);
//        p.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
//        return p;
//    }
//
//    private LlmRequest request() {
//        return new LlmRequest("SYSTEM-PROMPT-TEXT", "CONTEXT-BLOCK",
//                List.of(new LlmTurn(MessageRole.USER, "earlier question"),
//                        new LlmTurn(MessageRole.ASSISTANT, "earlier answer")),
//                "QUESTION-TEXT");
//    }
//
//    @Test
//    void success_returnsText_andSendsModelSystemQuestionAndKeyHeader() {
//        ClaudeLlmClient client = new ClaudeLlmClient(props("sk-test-key", Duration.ofSeconds(5)));
//
//        String reply = client.complete(request());
//
//        assertThat(reply).isEqualTo("Привет, это ответ");
//        assertThat(bodies).hasSize(1);
//        String body = bodies.get(0);
//        assertThat(body).contains("\"model\":\"claude-opus-5-5\"")
//                .contains("SYSTEM-PROMPT-TEXT").contains("QUESTION-TEXT").contains("CONTEXT-BLOCK")
//                .contains("earlier answer");
//        assertThat(keyHeaders.get(0)).isEqualTo("sk-test-key");
//        assertThat(body).contains("\"fallbacks\":\"default\"");
//        assertThat(betaHeaders.get(0)).isEqualTo("server-side-fallback-2026-07-01");
//    }
//
//    @Test
//    void refusal_throwsLlmUnavailable() {
//        responseBody = REFUSAL_BODY;
//        ClaudeLlmClient client = new ClaudeLlmClient(props("sk-test-key", Duration.ofSeconds(5)));
//
//        assertThatThrownBy(() -> client.complete(request())).isInstanceOf(LlmUnavailableException.class);
//    }
//
//    @Test
//    void serverError_retriedOnce_thenThrows() {
//        status = 500;
//        responseBody = "{\"type\":\"error\",\"error\":{\"type\":\"api_error\",\"message\":\"boom\"}}";
//        ClaudeLlmClient client = new ClaudeLlmClient(props("sk-secret-key", Duration.ofSeconds(5)));
//
//        assertThatThrownBy(() -> client.complete(request()))
//                .isInstanceOf(LlmUnavailableException.class)
//                .hasMessageNotContaining("sk-secret-key");
//        assertThat(requests.get()).isEqualTo(2);
//    }
//
//    @Test
//    void slowResponse_timesOut() {
//        delayMs = 3000;
//        ClaudeLlmClient client = new ClaudeLlmClient(props("sk-test-key", Duration.ofSeconds(1)));
//
//        long start = System.nanoTime();
//        assertThatThrownBy(() -> client.complete(request())).isInstanceOf(LlmUnavailableException.class);
//        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
//    }
//
//    @Test
//    void blankKey_notConfigured() {
//        assertThat(new ClaudeLlmClient(props("", Duration.ofSeconds(5))).isConfigured()).isFalse();
//        assertThat(new ClaudeLlmClient(props(null, Duration.ofSeconds(5))).isConfigured()).isFalse();
//        assertThat(new ClaudeLlmClient(props("k", Duration.ofSeconds(5))).isConfigured()).isTrue();
//    }
//}
