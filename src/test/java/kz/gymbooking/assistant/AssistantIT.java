//package kz.gymbooking.assistant;
//
//import static org.assertj.core.api.Assertions.assertThat;
//import static org.hamcrest.Matchers.blankOrNullString;
//import static org.hamcrest.Matchers.greaterThan;
//import static org.hamcrest.Matchers.not;
//import static org.mockito.ArgumentMatchers.any;
//import static org.mockito.ArgumentMatchers.anyInt;
//import static org.mockito.ArgumentMatchers.eq;
//import static org.mockito.Mockito.inOrder;
//import static org.mockito.Mockito.never;
//import static org.mockito.Mockito.times;
//import static org.mockito.Mockito.verify;
//import static org.mockito.Mockito.when;
//import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
//import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
//import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
//import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
//import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
//
//import java.time.Duration;
//import java.time.Instant;
//import java.util.ArrayList;
//import java.util.Collection;
//import java.util.List;
//import java.util.Map;
//import java.util.Optional;
//
//import kz.gymbooking.domain.AssistantMessage;
//import kz.gymbooking.domain.Booking;
//import kz.gymbooking.domain.GymClass;
//import kz.gymbooking.domain.Membership;
//import kz.gymbooking.domain.MessageRole;
//import kz.gymbooking.domain.ReplySource;
//import kz.gymbooking.domain.Role;
//import kz.gymbooking.domain.User;
//import kz.gymbooking.repository.Page;
//import kz.gymbooking.support.Fixtures;
//import kz.gymbooking.support.IntegrationTest;
//import org.junit.jupiter.api.BeforeEach;
//import org.junit.jupiter.api.Test;
//import org.mockito.ArgumentCaptor;
//import org.mockito.InOrder;
//import org.springframework.http.MediaType;
//import org.springframework.test.context.bean.override.mockito.MockitoBean;
//import org.springframework.test.web.servlet.ResultActions;
//
//class AssistantIT extends IntegrationTest {
//
//    private static final long CLIENT_ID = 17L;
//    private static final long OTHER_ID = 99L;
//
//    @MockitoBean LlmClient llm;
//
//    @BeforeEach
//    void emptyData() {
//        when(llm.isConfigured()).thenReturn(true);
//        when(classes.search(any(), anyInt(), anyInt())).thenReturn(new Page<>(List.of(), 0));
//        when(visits.search(any(), any(), any(), anyInt(), anyInt())).thenReturn(new Page<>(List.of(), 0));
//        when(bookings.searchByClient(any(), any(), any(), any(), anyInt(), anyInt()))
//                .thenReturn(new Page<>(List.of(), 0));
//    }
//
//    private ResultActions send(long userId, Role role, String text) throws Exception {
//        return mvc.perform(post("/assistant/messages").with(as(userId, role))
//                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("text", text))));
//    }
//
//    private static AssistantMessage message(long id, long userId, MessageRole role, String text, Instant at) {
//        AssistantMessage m = new AssistantMessage();
//        m.setId(id);
//        m.setUserId(userId);
//        m.setRole(role);
//        m.setText(text);
//        m.setSource(role == MessageRole.ASSISTANT ? ReplySource.FALLBACK : null);
//        m.setCreatedAt(at);
//        return m;
//    }
//
//    private List<AssistantMessage> savedMessages(int times) {
//        ArgumentCaptor<AssistantMessage> saved = ArgumentCaptor.forClass(AssistantMessage.class);
//        verify(assistantMessages, times(times)).save(saved.capture());
//        return saved.getAllValues();
//    }
//
//    private LlmRequest llmRequest() {
//        ArgumentCaptor<LlmRequest> request = ArgumentCaptor.forClass(LlmRequest.class);
//        verify(llm).complete(request.capture());
//        return request.getValue();
//    }
//
//    // ---- POST /assistant/messages
//
//    @Test
//    void send_llmAnswers_200_sourceLlm_savesUserThenAssistant() throws Exception {
//        when(llm.complete(any())).thenReturn("Ответ модели");
//
//        send(CLIENT_ID, Role.CLIENT, "  Сколько визитов осталось?  ")
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.source").value("LLM"))
//                .andExpect(jsonPath("$.reply.id").isNumber())
//                .andExpect(jsonPath("$.reply.role").value("ASSISTANT"))
//                .andExpect(jsonPath("$.reply.text").value("Ответ модели"))
//                .andExpect(jsonPath("$.reply.source").value("LLM"))
//                .andExpect(jsonPath("$.reply.createdAt").value("2026-11-16T10:00:00Z"));
//
//        InOrder order = inOrder(assistantMessages, llm);
//        order.verify(assistantMessages).save(any(AssistantMessage.class));
//        order.verify(llm).complete(any());
//        order.verify(assistantMessages).save(any(AssistantMessage.class));
//        List<AssistantMessage> saved = savedMessages(2);
//        AssistantMessage user = saved.get(0);
//        AssistantMessage reply = saved.get(1);
//        assertThat(user.getUserId()).isEqualTo(CLIENT_ID);
//        assertThat(user.getRole()).isEqualTo(MessageRole.USER);
//        assertThat(user.getText()).isEqualTo("Сколько визитов осталось?");
//        assertThat(user.getSource()).isNull();
//        assertThat(user.getCreatedAt()).isEqualTo(NOW);
//        assertThat(reply.getUserId()).isEqualTo(CLIENT_ID);
//        assertThat(reply.getRole()).isEqualTo(MessageRole.ASSISTANT);
//        assertThat(reply.getText()).isEqualTo("Ответ модели");
//        assertThat(reply.getSource()).isEqualTo(ReplySource.LLM);
//
//        LlmRequest request = llmRequest();
//        assertThat(request.system()).contains("gym");
//        assertThat(request.context()).contains("Роль: CLIENT");
//        assertThat(request.question()).isEqualTo("Сколько визитов осталось?");
//    }
//
//    @Test
//    void send_llmThrows_200_fallback() throws Exception {
//        when(llm.complete(any())).thenThrow(new LlmUnavailableException("timeout"));
//
//        send(CLIENT_ID, Role.CLIENT, "Когда следующее занятие?")
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.source").value("FALLBACK"))
//                .andExpect(jsonPath("$.reply.source").value("FALLBACK"))
//                .andExpect(jsonPath("$.reply.text").value(not(blankOrNullString())));
//
//        AssistantMessage reply = savedMessages(2).get(1);
//        assertThat(reply.getSource()).isEqualTo(ReplySource.FALLBACK);
//        assertThat(reply.getText()).isNotBlank();
//    }
//
//    @Test
//    void send_llmRuntimeException_200_fallback() throws Exception {
//        when(llm.complete(any())).thenThrow(new IllegalStateException("unexpected SDK failure"));
//
//        send(CLIENT_ID, Role.CLIENT, "Привет")
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.source").value("FALLBACK"));
//    }
//
//    @Test
//    void send_llmBlankReply_200_fallback() throws Exception {
//        when(llm.complete(any())).thenReturn("   ");
//
//        send(CLIENT_ID, Role.CLIENT, "Привет")
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.source").value("FALLBACK"));
//        assertThat(savedMessages(2).get(1).getText()).isNotBlank();
//    }
//
//    @Test
//    void send_llmNotConfigured_fallback_llmNeverCalled() throws Exception {
//        when(llm.isConfigured()).thenReturn(false);
//
//        send(CLIENT_ID, Role.CLIENT, "Привет")
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.source").value("FALLBACK"));
//
//        verify(llm, never()).complete(any());
//        assertThat(savedMessages(2)).extracting(AssistantMessage::getRole)
//                .containsExactly(MessageRole.USER, MessageRole.ASSISTANT);
//    }
//
//    @Test
//    void send_anyRole_200() throws Exception {
//        when(llm.complete(any())).thenReturn("Ответ");
//
//        send(5L, Role.STAFF, "Какие занятия завтра?")
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.source").value("LLM"));
//        assertThat(llmRequest().context()).contains("Роль: STAFF");
//    }
//
//    @Test
//    void send_blank_422() throws Exception {
//        send(CLIENT_ID, Role.CLIENT, "   ")
//                .andExpect(status().isUnprocessableContent())
//                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
//                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
//                .andExpect(jsonPath("$.errors[0].field").value("text"));
//        mvc.perform(post("/assistant/messages").with(as(CLIENT_ID, Role.CLIENT))
//                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
//                .andExpect(status().isUnprocessableContent());
//
//        verify(assistantMessages, never()).save(any());
//        verify(llm, never()).complete(any());
//    }
//
//    @Test
//    void send_1001Chars_422() throws Exception {
//        send(CLIENT_ID, Role.CLIENT, "a".repeat(1001))
//                .andExpect(status().isUnprocessableContent())
//                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
//                .andExpect(jsonPath("$.errors[0].field").value("text"));
//
//        verify(assistantMessages, never()).save(any());
//        verify(llm, never()).complete(any());
//    }
//
//    @Test
//    void send_1000Chars_200() throws Exception {
//        when(llm.complete(any())).thenReturn("Ответ");
//
//        send(CLIENT_ID, Role.CLIENT, "a".repeat(1000)).andExpect(status().isOk());
//    }
//
//    @Test
//    void send_21stInHour_429_RATE_LIMITED() throws Exception {
//        when(assistantMessages.countByUserIdAndRoleAndCreatedAtAfter(CLIENT_ID, MessageRole.USER,
//                NOW.minus(Duration.ofHours(1)))).thenReturn(20L);
//
//        send(CLIENT_ID, Role.CLIENT, "Привет")
//                .andExpect(status().isTooManyRequests())
//                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
//                .andExpect(jsonPath("$.status").value(429))
//                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
//
//        verify(assistantMessages, never()).save(any());
//        verify(llm, never()).complete(any());
//    }
//
//    @Test
//    void send_20thInHour_200() throws Exception {
//        when(llm.complete(any())).thenReturn("Ответ");
//        when(assistantMessages.countByUserIdAndRoleAndCreatedAtAfter(CLIENT_ID, MessageRole.USER,
//                NOW.minus(Duration.ofHours(1)))).thenReturn(19L);
//
//        send(CLIENT_ID, Role.CLIENT, "Привет").andExpect(status().isOk());
//    }
//
//    @Test
//    void send_historyIsLast10Chronological_withoutCurrentQuestion() throws Exception {
//        when(llm.complete(any())).thenReturn("Ответ");
//        // 12 stored messages, alternating roles, numbered oldest (1) to newest (12)
//        List<AssistantMessage> stored = new ArrayList<>();
//        for (int i = 12; i >= 1; i--) {
//            MessageRole role = i % 2 == 1 ? MessageRole.USER : MessageRole.ASSISTANT;
//            stored.add(message(i, CLIENT_ID, role, "m" + i, NOW.minus(Duration.ofMinutes(13 - i))));
//        }
//        when(assistantMessages.findRecent(eq(CLIENT_ID), anyInt()))
//                .thenAnswer(i -> stored.subList(0, Math.min(stored.size(), (int) i.getArgument(1))));
//
//        send(CLIENT_ID, Role.CLIENT, "Новый вопрос").andExpect(status().isOk());
//
//        LlmRequest request = llmRequest();
//        assertThat(request.history()).extracting(LlmTurn::text)
//                .containsExactly("m3", "m4", "m5", "m6", "m7", "m8", "m9", "m10", "m11", "m12");
//        assertThat(request.history().getFirst().role()).isEqualTo(MessageRole.USER);
//        assertThat(request.history().getLast().role()).isEqualTo(MessageRole.ASSISTANT);
//        assertThat(request.question()).isEqualTo("Новый вопрос");
//    }
//
//    @Test
//    void send_promptContainsOnlyOwnData() throws Exception {
//        when(llm.complete(any())).thenReturn("Ответ");
//        User caller = Fixtures.client();
//        when(users.findById(CLIENT_ID)).thenReturn(Optional.of(caller));
//        User other = Fixtures.client();
//        other.setId(OTHER_ID);
//        other.setEmail("other@example.com");
//        other.setFullName("Other Person");
//        when(users.findById(OTHER_ID)).thenReturn(Optional.of(other));
//        when(users.findById(3L)).thenReturn(Optional.of(Fixtures.trainerUser()));
//        when(trainers.findById(3L)).thenReturn(Optional.of(Fixtures.trainer()));
//
//        Membership own = Fixtures.membership();
//        own.setVisitsLeft(7);
//        Membership foreign = Fixtures.membership();
//        foreign.setClientId(OTHER_ID);
//        foreign.setVisitsLeft(3);
//        when(memberships.findByClientIdAndStatusIn(eq(CLIENT_ID), any())).thenReturn(List.of(own));
//        when(memberships.findByClientIdAndStatusIn(eq(OTHER_ID), any())).thenReturn(List.of(foreign));
//
//        GymClass ownClass = Fixtures.gymClass();
//        GymClass foreignClass = Fixtures.gymClass();
//        foreignClass.setId(77L);
//        foreignClass.setName("Secret Boxing");
//        foreignClass.setType("boxing");
//        Booking ownBooking = Fixtures.booking();
//        Booking foreignBooking = Fixtures.booking();
//        foreignBooking.setId(2L);
//        foreignBooking.setClientId(OTHER_ID);
//        foreignBooking.setClassId(77L);
//        when(bookings.searchByClient(eq(CLIENT_ID), any(), any(), any(), anyInt(), anyInt()))
//                .thenReturn(new Page<>(List.of(ownBooking), 1));
//        when(bookings.searchByClient(eq(OTHER_ID), any(), any(), any(), anyInt(), anyInt()))
//                .thenReturn(new Page<>(List.of(foreignBooking), 1));
//        when(classes.findAllByIdIn(any())).thenAnswer(i -> {
//            Collection<Long> ids = i.getArgument(0);
//            return List.of(ownClass, foreignClass).stream().filter(c -> ids.contains(c.getId())).toList();
//        });
//
//        List<AssistantMessage> stored = new ArrayList<>();
//        for (int i = 15; i >= 1; i--) {
//            stored.add(message(i, CLIENT_ID, MessageRole.USER, "m" + i, NOW.minus(Duration.ofMinutes(16 - i))));
//        }
//        when(assistantMessages.findRecent(eq(CLIENT_ID), anyInt()))
//                .thenAnswer(i -> stored.subList(0, Math.min(stored.size(), (int) i.getArgument(1))));
//        when(assistantMessages.findRecent(eq(OTHER_ID), anyInt()))
//                .thenReturn(List.of(message(500, OTHER_ID, MessageRole.USER, "foreign secret", NOW)));
//
//        send(CLIENT_ID, Role.CLIENT, "Что у меня?").andExpect(status().isOk());
//
//        LlmRequest request = llmRequest();
//        String context = request.context();
//        assertThat(context).contains("визитов осталось: 7").contains("Morning Yoga").contains("Dana Serikova");
//        assertThat(context).doesNotContain("визитов осталось: 3").doesNotContain("Secret Boxing")
//                .doesNotContain("Other Person").doesNotContain("other@example.com");
//        assertThat(context).doesNotContain(caller.getFullName()).doesNotContain("Aruzhan")
//                .doesNotContain(caller.getEmail()).doesNotContain(caller.getPhone());
//        assertThat(request.history()).hasSizeLessThanOrEqualTo(10)
//                .extracting(LlmTurn::text).doesNotContain("foreign secret");
//        String prompt = request.system() + context + request.history() + request.question();
//        assertThat(prompt).doesNotContain(caller.getEmail()).doesNotContain(caller.getFullName());
//        verify(assistantMessages, never()).findRecent(eq(OTHER_ID), anyInt());
//    }
//
//    @Test
//    void noToken_401() throws Exception {
//        mvc.perform(post("/assistant/messages").contentType(MediaType.APPLICATION_JSON)
//                        .content(json(Map.of("text", "Привет"))))
//                .andExpect(status().isUnauthorized());
//        mvc.perform(get("/assistant/messages")).andExpect(status().isUnauthorized());
//        mvc.perform(get("/assistant/suggestions")).andExpect(status().isUnauthorized());
//        verify(assistantMessages, never()).save(any());
//    }
//
//    // ---- GET /assistant/messages
//
//    @Test
//    void history_ownOnly_newestFirst() throws Exception {
//        when(assistantMessages.findRecent(CLIENT_ID, 20)).thenReturn(List.of(
//                message(2, CLIENT_ID, MessageRole.ASSISTANT, "Ответ", NOW),
//                message(1, CLIENT_ID, MessageRole.USER, "Вопрос", NOW.minusSeconds(5))));
//        when(assistantMessages.findRecent(eq(OTHER_ID), anyInt()))
//                .thenReturn(List.of(message(9, OTHER_ID, MessageRole.USER, "чужое", NOW)));
//
//        mvc.perform(get("/assistant/messages").with(as(CLIENT_ID, Role.CLIENT)))
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.length()").value(2))
//                .andExpect(jsonPath("$[0].id").value(2))
//                .andExpect(jsonPath("$[0].role").value("ASSISTANT"))
//                .andExpect(jsonPath("$[0].text").value("Ответ"))
//                .andExpect(jsonPath("$[0].source").value("FALLBACK"))
//                .andExpect(jsonPath("$[0].createdAt").value("2026-11-16T10:00:00Z"))
//                .andExpect(jsonPath("$[1].id").value(1))
//                .andExpect(jsonPath("$[1].role").value("USER"))
//                .andExpect(jsonPath("$[1].source").doesNotExist());
//
//        verify(assistantMessages, never()).findRecent(eq(OTHER_ID), anyInt());
//    }
//
//    @Test
//    void history_limitPassedThrough() throws Exception {
//        mvc.perform(get("/assistant/messages").param("limit", "100").with(as(CLIENT_ID, Role.CLIENT)))
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.length()").value(0));
//        verify(assistantMessages).findRecent(CLIENT_ID, 100);
//    }
//
//    @Test
//    void history_limit101_422() throws Exception {
//        mvc.perform(get("/assistant/messages").param("limit", "101").with(as(CLIENT_ID, Role.CLIENT)))
//                .andExpect(status().isUnprocessableContent())
//                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
//        mvc.perform(get("/assistant/messages").param("limit", "0").with(as(CLIENT_ID, Role.CLIENT)))
//                .andExpect(status().isUnprocessableContent());
//        verify(assistantMessages, never()).findRecent(any(), anyInt());
//    }
//
//    // ---- GET /assistant/suggestions
//
//    @Test
//    void suggestions_nonEmpty() throws Exception {
//        mvc.perform(get("/assistant/suggestions").with(as(3L, Role.TRAINER)))
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.length()").value(greaterThan(0)))
//                .andExpect(jsonPath("$[0]").isString());
//    }
//}
