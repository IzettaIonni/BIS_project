package kz.gymbooking.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import kz.gymbooking.domain.ClassStatus;
import kz.gymbooking.domain.GymClass;
import kz.gymbooking.domain.Membership;
import kz.gymbooking.domain.MembershipStatus;
import kz.gymbooking.domain.Role;
import kz.gymbooking.domain.Trainer;
import kz.gymbooking.domain.User;
import kz.gymbooking.dto.BookingResponse;
import kz.gymbooking.dto.CreateBookingRequest;
import kz.gymbooking.error.ApiException;
import kz.gymbooking.error.ErrorCode;
import kz.gymbooking.repository.GymClassRepository;
import kz.gymbooking.repository.MembershipRepository;
import kz.gymbooking.repository.TrainerRepository;
import kz.gymbooking.repository.UserRepository;
import kz.gymbooking.security.AuthUser;
import kz.gymbooking.service.BookingService;
import kz.gymbooking.support.DatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ConcurrencyIT extends DatabaseTest {

    private static final long TIMEOUT_SECONDS = 30;

    @Autowired BookingService bookingService;
    @Autowired UserRepository userRepo;
    @Autowired TrainerRepository trainerRepo;
    @Autowired MembershipRepository membershipRepo;
    @Autowired GymClassRepository classRepo;
    @Autowired Clock clock;
    @Autowired ZoneId gymZone;

    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    private AuthUser client1;
    private AuthUser client2;
    private GymClass lastSeatClass;

    @BeforeEach
    void fixtures() {
        Instant now = clock.instant();
        jdbc.update("INSERT INTO membership_plans (name, duration_days, price) VALUES ('Monthly', 30, 25000)");
        Long planId = jdbc.queryForObject("SELECT min(id) FROM membership_plans", Long.class);

        client1 = new AuthUser(member("c1@example.com", planId, now).getId(), Role.CLIENT);
        client2 = new AuthUser(member("c2@example.com", planId, now).getId(), Role.CLIENT);

        Trainer t = new Trainer();
        t.setUserId(user("t1@example.com", Role.TRAINER, now).getId());
        t.setSpecializations(List.of("yoga"));
        Long trainerId = trainerRepo.save(t).getId();

        GymClass c = new GymClass();
        c.setName("Last seat yoga");
        c.setType("yoga");
        c.setTrainerId(trainerId);
        c.setStartTime(now.plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS));
        c.setDurationMin(60);
        c.setRoom("Hall A");
        c.setCapacity(1);
        c.setStatus(ClassStatus.SCHEDULED);
        lastSeatClass = classRepo.save(c);
    }

    @AfterEach
    void shutdown() {
        pool.shutdownNow();
    }

    private User user(String email, Role role, Instant now) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash("{hash}");
        u.setFullName(email);
        u.setRole(role);
        u.setCreatedAt(now);
        return userRepo.save(u);
    }

    private User member(String email, Long planId, Instant now) {
        User u = user(email, Role.CLIENT, now);
        LocalDate today = LocalDate.ofInstant(now, gymZone);
        Membership m = new Membership();
        m.setClientId(u.getId());
        m.setPlanId(planId);
        m.setStartDate(today.minusDays(1));
        m.setEndDate(today.plusDays(30));
        m.setVisitsLeft(null);
        m.setStatus(MembershipStatus.ACTIVE);
        membershipRepo.save(m);
        return u;
    }

    /** Runs both calls released by one latch; returns each call's result or the exception it threw. */
    private List<Object> runTogether(Callable<BookingResponse> a, Callable<BookingResponse> b) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<BookingResponse>> futures = new ArrayList<>();
        for (Callable<BookingResponse> call : List.of(a, b)) {
            futures.add(pool.submit(() -> {
                start.await();
                return call.call();
            }));
        }
        start.countDown();
        List<Object> outcomes = new ArrayList<>();
        for (Future<BookingResponse> f : futures) {
            try {
                outcomes.add(f.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            } catch (ExecutionException e) {
                outcomes.add(e.getCause());
            }
        }
        return outcomes;
    }

    private int bookedRows() {
        return jdbc.queryForObject("SELECT count(*) FROM bookings WHERE class_id = ? AND status = 'BOOKED'",
                Integer.class, lastSeatClass.getId());
    }

    @Test
    void lastSeat_twoParallelBookings_oneWins() throws Exception {
        CreateBookingRequest req = new CreateBookingRequest(lastSeatClass.getId());

        List<Object> outcomes = runTogether(
                () -> bookingService.create(client1, req, null),
                () -> bookingService.create(client2, req, null));

        assertThat(outcomes).filteredOn(BookingResponse.class::isInstance).hasSize(1);
        assertThat(outcomes).filteredOn(ApiException.class::isInstance).singleElement()
                .extracting(o -> ((ApiException) o).getCode()).isEqualTo(ErrorCode.CLASS_FULL);
        assertThat(bookedRows()).isEqualTo(1);
    }

    @Test
    void sameIdempotencyKey_parallel_sameBookingId() throws Exception {
        CreateBookingRequest req = new CreateBookingRequest(lastSeatClass.getId());
        UUID key = UUID.randomUUID();

        List<Object> outcomes = runTogether(
                () -> bookingService.create(client1, req, key),
                () -> bookingService.create(client1, req, key));

        assertThat(outcomes).allMatch(BookingResponse.class::isInstance, "both calls return a booking");
        assertThat(((BookingResponse) outcomes.get(0)).id()).isEqualTo(((BookingResponse) outcomes.get(1)).id());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bookings", Integer.class)).isEqualTo(1);
        assertThat(bookedRows()).isEqualTo(1);
    }
}
