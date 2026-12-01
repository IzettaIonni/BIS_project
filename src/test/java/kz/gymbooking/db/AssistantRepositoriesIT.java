package kz.gymbooking.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import kz.gymbooking.domain.AssistantMessage;
import kz.gymbooking.domain.MessageRole;
import kz.gymbooking.domain.ReplySource;
import kz.gymbooking.domain.Role;
import kz.gymbooking.domain.User;
import kz.gymbooking.repository.AssistantMessageRepository;
import kz.gymbooking.repository.UserRepository;
import kz.gymbooking.support.DatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AssistantRepositoriesIT extends DatabaseTest {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired UserRepository userRepo;
    @Autowired AssistantMessageRepository messageRepo;

    private Long me;
    private Long other;

    @BeforeEach
    void fixtures() {
        me = user("me@example.com");
        other = user("other@example.com");
    }

    private Long user(String email) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash("{hash}");
        u.setFullName(email);
        u.setRole(Role.CLIENT);
        u.setCreatedAt(T0);
        return userRepo.save(u).getId();
    }

    private AssistantMessage message(Long userId, MessageRole role, ReplySource source, Instant at, String text) {
        AssistantMessage m = new AssistantMessage();
        m.setUserId(userId);
        m.setRole(role);
        m.setText(text);
        m.setSource(source);
        m.setCreatedAt(at);
        return messageRepo.save(m);
    }

    @Test
    void save_roundTripsAllFields() {
        AssistantMessage saved = message(me, MessageRole.ASSISTANT, ReplySource.FALLBACK, T0, "reply");

        assertThat(saved.getId()).isNotNull();
        AssistantMessage loaded = messageRepo.findRecent(me, 1).getFirst();
        assertThat(loaded.getId()).isEqualTo(saved.getId());
        assertThat(loaded.getUserId()).isEqualTo(me);
        assertThat(loaded.getRole()).isEqualTo(MessageRole.ASSISTANT);
        assertThat(loaded.getSource()).isEqualTo(ReplySource.FALLBACK);
        assertThat(loaded.getText()).isEqualTo("reply");
        assertThat(loaded.getCreatedAt()).isEqualTo(T0);
    }

    @Test
    void findRecent_newestFirst_limited_ownOnly() {
        AssistantMessage q1 = message(me, MessageRole.USER, null, T0, "q1");
        AssistantMessage a1 = message(me, MessageRole.ASSISTANT, ReplySource.LLM, T0.plusSeconds(5), "a1");
        AssistantMessage q2 = message(me, MessageRole.USER, null, T0.plusSeconds(60), "q2");
        // same instant as q2: the later id comes first
        AssistantMessage a2 = message(me, MessageRole.ASSISTANT, ReplySource.FALLBACK, T0.plusSeconds(60), "a2");
        message(other, MessageRole.USER, null, T0.plusSeconds(120), "someone else");

        assertThat(messageRepo.findRecent(me, 10)).extracting(AssistantMessage::getId)
                .containsExactly(a2.getId(), q2.getId(), a1.getId(), q1.getId());
        assertThat(messageRepo.findRecent(me, 2)).extracting(AssistantMessage::getText)
                .containsExactly("a2", "q2");
        assertThat(messageRepo.findRecent(other, 10)).extracting(AssistantMessage::getText)
                .containsExactly("someone else");
    }

    @Test
    void countUserMessagesSince() {
        Instant hourAgo = T0.minusSeconds(3600);
        message(me, MessageRole.USER, null, hourAgo, "exactly at the bound");
        message(me, MessageRole.USER, null, hourAgo.plusSeconds(1), "inside");
        message(me, MessageRole.USER, null, T0, "inside too");
        message(me, MessageRole.ASSISTANT, ReplySource.FALLBACK, T0, "answers are not counted");
        message(other, MessageRole.USER, null, T0, "other user");

        assertThat(messageRepo.countByUserIdAndRoleAndCreatedAtAfter(me, MessageRole.USER, hourAgo)).isEqualTo(2);
        assertThat(messageRepo.countByUserIdAndRoleAndCreatedAtAfter(me, MessageRole.ASSISTANT, hourAgo))
                .isEqualTo(1);
        assertThat(messageRepo.countByUserIdAndRoleAndCreatedAtAfter(other, MessageRole.USER, T0)).isZero();
    }
}
