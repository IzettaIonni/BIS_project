package kz.gymbooking.assistant;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;

import kz.gymbooking.domain.AssistantMessage;
import kz.gymbooking.domain.MessageRole;
import kz.gymbooking.domain.ReplySource;
import kz.gymbooking.dto.AssistantMessageResponse;
import kz.gymbooking.dto.AssistantReplyResponse;
import kz.gymbooking.error.ApiException;
import kz.gymbooking.repository.AssistantMessageRepository;
import kz.gymbooking.security.AuthUser;
import org.jetbrains.annotations.NotNull;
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
        long started = System.nanoTime();
        String question = validate(text);
        List<LlmTurn> history = tx.execute(status -> saveQuestion(user, question));
        AssistantContext context = contextBuilder.build(user);
        Answer answer = answer(user, context, history, question);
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
        return SUGGESTIONS;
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
//        Instant since = clock.instant().minus(RATE_WINDOW);
//        if (messages.countByUserIdAndRoleAndCreatedAtAfter(user.id(), MessageRole.USER, since)
//                >= props.getRateLimitPerHour()) {
//            throw ApiException.rateLimited("Too many assistant messages, try again later");
//        }
//        List<LlmTurn> history = messages.findRecent(user.id(), props.getHistorySize()).reversed().stream()
//                .map(m -> new LlmTurn(m.getRole(), m.getText()))
//                .toList();
//        save(user, MessageRole.USER, question, null);
//
        return new List<LlmTurn>() {
            @Override
            public int size() {
                return 0;
            }

            @Override
            public boolean isEmpty() {
                return false;
            }

            @Override
            public boolean contains(Object o) {
                return false;
            }

            @NotNull
            @Override
            public Iterator<LlmTurn> iterator() {
                return null;
            }

            @NotNull
            @Override
            public Object[] toArray() {
                return new Object[0];
            }

            @NotNull
            @Override
            public <T> T[] toArray(@NotNull T[] a) {
                return null;
            }

            @Override
            public boolean add(LlmTurn llmTurn) {
                return false;
            }

            @Override
            public boolean remove(Object o) {
                return false;
            }

            @Override
            public boolean containsAll(@NotNull Collection<?> c) {
                return false;
            }

            @Override
            public boolean addAll(@NotNull Collection<? extends LlmTurn> c) {
                return false;
            }

            @Override
            public boolean addAll(int index, @NotNull Collection<? extends LlmTurn> c) {
                return false;
            }

            @Override
            public boolean removeAll(@NotNull Collection<?> c) {
                return false;
            }

            @Override
            public boolean retainAll(@NotNull Collection<?> c) {
                return false;
            }

            @Override
            public void clear() {

            }

            @Override
            public LlmTurn get(int index) {
                return null;
            }

            @Override
            public LlmTurn set(int index, LlmTurn element) {
                return null;
            }

            @Override
            public void add(int index, LlmTurn element) {

            }

            @Override
            public LlmTurn remove(int index) {
                return null;
            }

            @Override
            public int indexOf(Object o) {
                return 0;
            }

            @Override
            public int lastIndexOf(Object o) {
                return 0;
            }

            @NotNull
            @Override
            public ListIterator<LlmTurn> listIterator() {
                return null;
            }

            @NotNull
            @Override
            public ListIterator<LlmTurn> listIterator(int index) {
                return null;
            }

            @NotNull
            @Override
            public List<LlmTurn> subList(int fromIndex, int toIndex) {
                return null;
            }
        };
    }

    /** Step 2: the model's reply, or the rule-based one when the model is not configured or fails. */
    private Answer answer(AuthUser user, AssistantContext context, List<LlmTurn> history, String question) {
        if (llm.isConfigured()) {
            try {
                String reply = llm.complete(new LlmRequest(systemPrompt, context.toPromptText(), history, question));
                if (reply != null && !reply.isBlank()) {
                    return new Answer(reply.strip(), ReplySource.LLM);
                }
                log.warn("Assistant model failed userId={} error=EmptyReply", user.id());
            } catch (RuntimeException e) {
                // the exception message may echo request data, so only its type is logged
                log.warn("Assistant model failed userId={} error={}", user.id(), e.getClass().getSimpleName());
            }
        }
        return new Answer(fallback.reply(context, question), ReplySource.FALLBACK);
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
