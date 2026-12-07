package kz.gymbooking.assistant;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import kz.gymbooking.domain.AssistantMessage;
import kz.gymbooking.domain.MessageRole;
import kz.gymbooking.domain.ReplySource;
import kz.gymbooking.dto.AssistantMessageResponse;
import kz.gymbooking.dto.AssistantReplyResponse;
import kz.gymbooking.error.ApiException;
import kz.gymbooking.repository.AssistantMessageRepository;
import kz.gymbooking.security.AuthUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Chat with the gym assistant. A question runs in three short steps so that no database connection is held while
 * the model answers: (1) rate limit, load history, save the USER message; (2) build the context and ask the model,
 * or the fallback responder; (3) save the ASSISTANT reply. Only the user id, duration and reply source are logged,
 * never the question, the reply or the context.
 */
@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);

    static final int MAX_TEXT = 1000;
    static final Duration RATE_WINDOW = Duration.ofHours(1);
    static final String SYSTEM_PROMPT_RESOURCE = "assistant/system-prompt.md";

    static final List<String> SUGGESTIONS = List.of(
            "Сколько визитов у меня осталось?",
            "Когда моё ближайшее занятие?",
            "Какие занятия есть на этой неделе?",
            "Как часто я хожу в зал?",
            "Какой у меня был пульс на последних тренировках?");
    static final List<String> SUGGESTIONS_EN = List.of(
            "How many visits do I have left?",
            "When is my next class?",
            "What classes are there this week?",
            "How often do I go to the gym?",
            "What was my heart rate in recent workouts?");
    static final List<String> SUGGESTIONS_KZ = List.of(
            "Маған неше бару қалды?",
            "Жақын сабағым қашан?",
            "Осы аптада қандай сабақтар бар?",
            "Мен залға қаншалықты жиі барамын?",
            "Соңғы жаттығуларда пульсім қандай болды?");

    private final AssistantMessageRepository messages;
    private final AssistantContextBuilder contextBuilder;
    private final FallbackResponder fallback;
    private final LlmClient llm;
    private final AssistantProperties props;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final String systemPrompt;

    public AssistantService(AssistantMessageRepository messages, AssistantContextBuilder contextBuilder,
                            FallbackResponder fallback, LlmClient llm, AssistantProperties props,
                            PlatformTransactionManager txManager, Clock clock) {
        this.messages = messages;
        this.contextBuilder = contextBuilder;
        this.fallback = fallback;
        this.llm = llm;
        this.props = props;
        this.tx = new TransactionTemplate(txManager);
        this.clock = clock;
        this.systemPrompt = loadSystemPrompt();
    }

    private record Answer(String text, ReplySource source) {
    }

    public AssistantReplyResponse send(AuthUser user, String text) {
        return send(user, text, ReplyLanguage.RU);
    }

    public AssistantReplyResponse send(AuthUser user, String text, ReplyLanguage lang) {
        long started = System.nanoTime();
        String question = validate(text);
        List<LlmTurn> history = tx.execute(status -> saveQuestion(user, question));
        AssistantContext context = contextBuilder.build(user);
        Answer answer = answer(user, context, history, question, lang);
        AssistantMessage reply = tx.execute(status -> save(user, MessageRole.ASSISTANT, answer.text(),
                answer.source()));
        log.info("Assistant reply userId={} source={} durationMs={}", user.id(), answer.source(),
                Duration.ofNanos(System.nanoTime() - started).toMillis());
        return new AssistantReplyResponse(AssistantMessageResponse.of(reply), answer.source());
    }

    @Transactional(readOnly = true)
    public List<AssistantMessageResponse> history(AuthUser user, int limit) {
        return messages.findRecent(user.id(), limit).stream().map(AssistantMessageResponse::of).toList();
    }

    public List<String> suggestions() {
        return suggestions(ReplyLanguage.RU);
    }

    public List<String> suggestions(ReplyLanguage lang) {
        return switch (lang == null ? ReplyLanguage.RU : lang) {
            case EN -> SUGGESTIONS_EN;
            case KZ -> SUGGESTIONS_KZ;
            case RU -> SUGGESTIONS;
        };
    }

    private static String validate(String text) {
        String question = text == null ? "" : text.strip();
        if (question.isEmpty()) {
            throw ApiException.validation("text", "must not be blank");
        }
        if (question.length() > MAX_TEXT) {
            throw ApiException.validation("text", "size must be between 1 and " + MAX_TEXT);
        }
        return question;
    }

    /**
     * Step 1: rejects the request when the user already sent the hourly limit of questions, otherwise saves the
     * question and returns the earlier conversation (oldest first), read before the save so it never holds it.
     */
    private List<LlmTurn> saveQuestion(AuthUser user, String question) {
        Instant since = clock.instant().minus(RATE_WINDOW);
        if (messages.countByUserIdAndRoleAndCreatedAtAfter(user.id(), MessageRole.USER, since)
                >= props.getRateLimitPerHour()) {
            throw ApiException.rateLimited("Too many assistant messages, try again later");
        }
        List<AssistantMessage> recent = new ArrayList<>(messages.findRecent(user.id(), props.getHistorySize()));
        Collections.reverse(recent); // oldest first
        List<LlmTurn> history = recent.stream()
                .map(m -> new LlmTurn(m.getRole(), m.getText()))
                .toList();
        save(user, MessageRole.USER, question, null);
        return history;
    }

    /** Step 2: the model's reply, or the rule-based one when the model is not configured or fails. */
    private Answer answer(AuthUser user, AssistantContext context, List<LlmTurn> history, String question,
                          ReplyLanguage lang) {
        if (llm.isConfigured()) {
            try {
                String reply = llm.complete(new LlmRequest(systemPrompt,
                        context.toPromptText() + "\n" + interfaceLanguage(lang), history, question));
                if (reply != null && !reply.isBlank()) {
                    return new Answer(reply.strip(), ReplySource.LLM);
                }
                log.warn("Assistant model failed userId={} error=EmptyReply", user.id());
            } catch (LlmUnavailableException e) {
                // the clients build these messages themselves, without the key, the prompt or the reply
                log.warn("Assistant model failed userId={} error={}", user.id(), e.getMessage());
            } catch (RuntimeException e) {
                // the exception message may echo request data, so only its type is logged
                log.warn("Assistant model failed userId={} error={}", user.id(), e.getClass().getSimpleName());
            }
        }
        return new Answer(fallback.reply(context, question, lang), ReplySource.FALLBACK);
    }

    /** The UI language is told to the model, which otherwise follows the Russian context and history. */
    static String interfaceLanguage(ReplyLanguage lang) {
        return "Язык интерфейса: " + switch (lang == null ? ReplyLanguage.RU : lang) {
            case EN -> "English";
            case KZ -> "Kazakh (қазақша)";
            case RU -> "Russian";
        };
    }

    private AssistantMessage save(AuthUser user, MessageRole role, String text, ReplySource source) {
        AssistantMessage m = new AssistantMessage();
        m.setUserId(user.id());
        m.setRole(role);
        m.setText(text);
        m.setSource(source);
        m.setCreatedAt(clock.instant());
        return messages.save(m);
    }

    private static String loadSystemPrompt() {
        try {
            return new ClassPathResource(SYSTEM_PROMPT_RESOURCE).getContentAsString(StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + SYSTEM_PROMPT_RESOURCE, e);
        }
    }
}
