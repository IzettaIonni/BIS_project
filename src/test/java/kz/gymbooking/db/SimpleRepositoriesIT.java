package kz.gymbooking.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import kz.gymbooking.domain.Device;
import kz.gymbooking.domain.DeviceStatus;
import kz.gymbooking.domain.Membership;
import kz.gymbooking.domain.MembershipStatus;
import kz.gymbooking.domain.RefreshToken;
import kz.gymbooking.domain.Role;
import kz.gymbooking.domain.Trainer;
import kz.gymbooking.domain.User;
import kz.gymbooking.domain.Visit;
import kz.gymbooking.repository.Page;
import kz.gymbooking.support.DatabaseTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import kz.gymbooking.repository.DeviceRepository;
import kz.gymbooking.repository.MembershipPlanRepository;
import kz.gymbooking.repository.MembershipRepository;
import kz.gymbooking.repository.RefreshTokenRepository;
import kz.gymbooking.repository.TrainerRepository;
import kz.gymbooking.repository.UsedQrNonceRepository;
import kz.gymbooking.repository.UserRepository;
import kz.gymbooking.repository.VisitRepository;

class SimpleRepositoriesIT extends DatabaseTest {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired UserRepository userRepo;
    @Autowired TrainerRepository trainerRepo;
    @Autowired MembershipPlanRepository planRepo;
    @Autowired MembershipRepository membershipRepo;
    @Autowired VisitRepository visitRepo;
    @Autowired DeviceRepository deviceRepo;
    @Autowired RefreshTokenRepository tokenRepo;
    @Autowired UsedQrNonceRepository nonceRepo;

    private User user(String email, String name, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash("{hash}");
        u.setFullName(name);
        u.setRole(role);
        u.setCreatedAt(T0);
        return userRepo.save(u);
    }

    @Test
    void findByEmailIgnoreCase_matchesAnyCase() {
        user("aruzhan@example.com", "Aruzhan", Role.CLIENT);

        assertThat(userRepo.findByEmailIgnoreCase("Aruzhan@Example.COM")).isPresent();
        assertThat(userRepo.existsByEmailIgnoreCase("ARUZHAN@example.com")).isTrue();
        assertThat(userRepo.existsByEmailIgnoreCase("other@example.com")).isFalse();
    }

    @Test
    void userSearch_filtersByRoleAndQ_andPages() {
        for (int i = 1; i <= 5; i++) {
            user("client" + i + "@example.com", "Client " + i, Role.CLIENT);
        }
        user("boss@example.com", "Boss Admin", Role.ADMIN);

        Page<User> page = userRepo.search(Role.CLIENT, null, 2, 2);
        assertThat(page.items()).hasSize(2);
        assertThat(page.total()).isEqualTo(5);
        assertThat(page.items()).extracting(User::getEmail).containsExactly("client3@example.com", "client4@example.com");

        assertThat(userRepo.search(null, "BOSS", 10, 0).items()).extracting(User::getRole).containsExactly(Role.ADMIN);
        assertThat(userRepo.search(Role.CLIENT, "client 5", 10, 0).total()).isEqualTo(1);
        assertThat(userRepo.search(null, null, 10, 0).total()).isEqualTo(6);
    }

    @Test
    void trainerSearch_bySpecialization() {
        User u1 = user("t1@example.com", "T One", Role.TRAINER);
        User u2 = user("t2@example.com", "T Two", Role.TRAINER);
        Trainer yoga = new Trainer();
        yoga.setUserId(u1.getId());
        yoga.setSpecializations(List.of("yoga", "pilates"));
        yoga.setBio("bio");
        trainerRepo.save(yoga);
        Trainer box = new Trainer();
        box.setUserId(u2.getId());
        box.setSpecializations(List.of("boxing"));
        trainerRepo.save(box);

        Page<Trainer> found = trainerRepo.search("Yoga", 10, 0);
        assertThat(found.total()).isEqualTo(1);
        assertThat(found.items().get(0).getSpecializations()).containsExactlyInAnyOrder("yoga", "pilates");
        assertThat(trainerRepo.search(null, 10, 0).total()).isEqualTo(2);
        assertThat(trainerRepo.search(null, 1, 1).items()).hasSize(1);
        assertThat(trainerRepo.findByUserId(u2.getId()).orElseThrow().getSpecializations()).containsExactly("boxing");
        assertThat(trainerRepo.findById(yoga.getId()).orElseThrow().getBio()).isEqualTo("bio");
    }

    @Test
    void markUsed_secondCallReturnsFalse() {
        assertThat(nonceRepo.existsByNonce("n1")).isFalse();
        assertThat(nonceRepo.markUsed("n1", T0.plusSeconds(60))).isTrue();
        assertThat(nonceRepo.markUsed("n1", T0.plusSeconds(60))).isFalse();
        assertThat(nonceRepo.existsByNonce("n1")).isTrue();
    }

    @Test
    void revokeIfActive_secondCallReturnsFalse() {
        User u = user("a@example.com", "A", Role.CLIENT);
        RefreshToken t = token(u, "h1", T0.plusSeconds(60));

        assertThat(tokenRepo.revokeIfActive(t.getId())).isTrue();
        assertThat(tokenRepo.revokeIfActive(t.getId())).isFalse();
        assertThat(tokenRepo.findByTokenHash("h1").orElseThrow().isRevoked()).isTrue();

        RefreshToken a = token(u, "h2", T0.plusSeconds(60));
        token(u, "h3", T0.plusSeconds(60));
        tokenRepo.revokeAllByUserId(u.getId());
        assertThat(tokenRepo.findByTokenHash("h2").orElseThrow().isRevoked()).isTrue();
        assertThat(tokenRepo.findByTokenHash("h3").orElseThrow().isRevoked()).isTrue();
        assertThat(tokenRepo.revokeIfActive(a.getId())).isFalse();
    }

    private RefreshToken token(User u, String hash, Instant expires) {
        RefreshToken t = new RefreshToken();
        t.setUserId(u.getId());
        t.setTokenHash(hash);
        t.setExpiresAt(expires);
        return tokenRepo.save(t);
    }

    @Test
    void deleteExpired_removesOnlyExpired() {
        User u = user("a@example.com", "A", Role.CLIENT);
        token(u, "old", T0.minusSeconds(1));
        token(u, "fresh", T0.plusSeconds(60));
        assertThat(tokenRepo.deleteExpired(T0)).isEqualTo(1);
        assertThat(tokenRepo.findByTokenHash("old")).isEmpty();
        assertThat(tokenRepo.findByTokenHash("fresh")).isPresent();

        nonceRepo.markUsed("old", T0.minusSeconds(1));
        nonceRepo.markUsed("fresh", T0.plusSeconds(60));
        assertThat(nonceRepo.deleteExpired(T0)).isEqualTo(1);
        assertThat(nonceRepo.existsByNonce("old")).isFalse();
        assertThat(nonceRepo.existsByNonce("fresh")).isTrue();
    }

    private Membership membership(User u, LocalDate start, LocalDate end, MembershipStatus status) {
        jdbc.update("INSERT INTO membership_plans (name, duration_days, price) SELECT 'p', 30, 1000 "
                + "WHERE NOT EXISTS (SELECT 1 FROM membership_plans)");
        Long planId = jdbc.queryForObject("SELECT min(id) FROM membership_plans", Long.class);
        Membership m = new Membership();
        m.setClientId(u.getId());
        m.setPlanId(planId);
        m.setStartDate(start);
        m.setEndDate(end);
        m.setStatus(status);
        return membershipRepo.save(m);
    }

    @Test
    void membership_findActiveEndedBefore() {
        User u = user("a@example.com", "A", Role.CLIENT);
        LocalDate today = LocalDate.parse("2026-12-01");
        membership(u, today.minusDays(40), today.minusDays(10), MembershipStatus.ACTIVE);
        membership(u, today.minusDays(10), today.minusDays(1), MembershipStatus.FROZEN);
        membership(u, today.minusDays(5), today, MembershipStatus.ACTIVE);
        membership(u, today.minusDays(5), today.plusDays(5), MembershipStatus.ACTIVE);

        List<Membership> ended = membershipRepo.findActiveEndedBefore(today);
        assertThat(ended).hasSize(1);
        assertThat(ended.get(0).getEndDate()).isEqualTo(today.minusDays(10));
        assertThat(planRepo.findAll()).hasSize(1);
        assertThat(planRepo.findById(planRepo.findAll().get(0).getId())).isPresent();
    }

    @Test
    void findByClientIdAndStatusIn() {
        User u = user("a@example.com", "A", Role.CLIENT);
        User other = user("b@example.com", "B", Role.CLIENT);
        LocalDate today = LocalDate.parse("2026-12-01");
        membership(u, today.minusDays(60), today.minusDays(30), MembershipStatus.EXPIRED);
        membership(u, today.minusDays(5), today.plusDays(5), MembershipStatus.ACTIVE);
        membership(u, today.minusDays(20), today.plusDays(5), MembershipStatus.FROZEN);
        membership(other, today, today.plusDays(5), MembershipStatus.ACTIVE);

        assertThat(membershipRepo.findByClientIdAndStatusIn(u.getId(),
                List.of(MembershipStatus.ACTIVE, MembershipStatus.FROZEN))).hasSize(2);
        List<Membership> all = membershipRepo.findByClientId(u.getId());
        assertThat(all).extracting(Membership::getStartDate)
                .containsExactly(today.minusDays(5), today.minusDays(20), today.minusDays(60));
    }

    @Test
    void visitSearch_userAndPeriodFilter_newestFirst_paged() {
        User u = user("a@example.com", "A", Role.CLIENT);
        User other = user("b@example.com", "B", Role.CLIENT);
        for (int i = 0; i < 5; i++) {
            visit(u, T0.plus(i, ChronoUnit.HOURS));
        }
        visit(other, T0);

        Page<Visit> all = visitRepo.search(u.getId(), null, null, 2, 0);
        assertThat(all.total()).isEqualTo(5);
        assertThat(all.items()).extracting(Visit::getCheckedInAt).containsExactly(T0.plus(4, ChronoUnit.HOURS), T0.plus(3, ChronoUnit.HOURS));

        Page<Visit> window = visitRepo.search(u.getId(), T0.plus(1, ChronoUnit.HOURS), T0.plus(4, ChronoUnit.HOURS), 10, 0);
        assertThat(window.items()).extracting(Visit::getCheckedInAt)
                .containsExactly(T0.plus(3, ChronoUnit.HOURS), T0.plus(2, ChronoUnit.HOURS), T0.plus(1, ChronoUnit.HOURS));
        assertThat(visitRepo.search(u.getId(), null, null, 2, 4).items()).hasSize(1);
    }

    private void visit(User u, Instant at) {
        Visit v = new Visit();
        v.setUserId(u.getId());
        v.setGate("main");
        v.setCheckedInAt(at);
        visitRepo.save(v);
    }

    @Test
    void devices_findByUserIdAndStatusNot() {
        User u = user("a@example.com", "A", Role.CLIENT);
        device(u, DeviceStatus.CONNECTED);
        device(u, DeviceStatus.DISCONNECTED);

        List<Device> found = deviceRepo.findByUserIdAndStatusNot(u.getId(), DeviceStatus.DISCONNECTED);
        assertThat(found).hasSize(1);
        assertThat(deviceRepo.findById(found.get(0).getId())).isPresent();
    }

    private void device(User u, DeviceStatus status) {
        Device d = new Device();
        d.setUserId(u.getId());
        d.setProvider("apple-health");
        d.setName("Watch");
        d.setStatus(status);
        d.setConnectedAt(T0);
        deviceRepo.save(d);
    }
}
