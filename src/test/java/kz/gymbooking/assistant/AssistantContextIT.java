//package kz.gymbooking.assistant;
//
//import static org.assertj.core.api.Assertions.assertThat;
//
//import java.time.Clock;
//import java.time.Duration;
//import java.time.Instant;
//import java.time.LocalDate;
//import java.time.LocalDateTime;
//import java.time.ZoneId;
//import java.time.format.DateTimeFormatter;
//import java.time.temporal.ChronoUnit;
//import java.util.List;
//
//import kz.gymbooking.domain.Booking;
//import kz.gymbooking.domain.BookingStatus;
//import kz.gymbooking.domain.ClassStatus;
//import kz.gymbooking.domain.Device;
//import kz.gymbooking.domain.DeviceStatus;
//import kz.gymbooking.domain.GymClass;
//import kz.gymbooking.domain.Membership;
//import kz.gymbooking.domain.MembershipStatus;
//import kz.gymbooking.domain.Metric;
//import kz.gymbooking.domain.MetricType;
//import kz.gymbooking.domain.Role;
//import kz.gymbooking.domain.Trainer;
//import kz.gymbooking.domain.User;
//import kz.gymbooking.domain.Visit;
//import kz.gymbooking.repository.BookingRepository;
//import kz.gymbooking.repository.DeviceRepository;
//import kz.gymbooking.repository.GymClassRepository;
//import kz.gymbooking.repository.MembershipRepository;
//import kz.gymbooking.repository.MetricRepository;
//import kz.gymbooking.repository.TrainerRepository;
//import kz.gymbooking.repository.UserRepository;
//import kz.gymbooking.repository.VisitRepository;
//import kz.gymbooking.security.AuthUser;
//import kz.gymbooking.support.DatabaseTest;
//import org.junit.jupiter.api.BeforeEach;
//import org.junit.jupiter.api.Test;
//import org.springframework.beans.factory.annotation.Autowired;
//
///** Real data; fixture times are relative to the application clock, rendered times computed the same way. */
//class AssistantContextIT extends DatabaseTest {
//
//    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
//
//    @Autowired AssistantContextBuilder builder;
//    @Autowired FallbackResponder fallback;
//    @Autowired Clock clock;
//    @Autowired ZoneId gymZone;
//    @Autowired UserRepository userRepo;
//    @Autowired TrainerRepository trainerRepo;
//    @Autowired GymClassRepository classRepo;
//    @Autowired BookingRepository bookingRepo;
//    @Autowired MembershipRepository membershipRepo;
//    @Autowired VisitRepository visitRepo;
//    @Autowired DeviceRepository deviceRepo;
//    @Autowired MetricRepository metricRepo;
//
//    private Instant now;
//    private User trainerUser;
//    private Long trainerId;
//    private User client;
//    private Long planId;
//
//    @BeforeEach
//    void fixtures() {
//        now = clock.instant().truncatedTo(ChronoUnit.MINUTES);
//        trainerUser = user("dana.trainer@example.com", "Dana Serikova", Role.TRAINER);
//        Trainer t = new Trainer();
//        t.setUserId(trainerUser.getId());
//        t.setSpecializations(List.of("yoga"));
//        trainerId = trainerRepo.save(t).getId();
//        client = user("aruzhan@example.com", "Aruzhan Bekova", Role.CLIENT);
//        planId = jdbc.queryForObject("INSERT INTO membership_plans (name, duration_days, visit_limit, price) "
//                + "VALUES ('12 Visits', 60, 12, 18000) RETURNING id", Long.class);
//    }
//
//    // ---- fixtures
//
//    private User user(String email, String fullName, Role role) {
//        User u = new User();
//        u.setEmail(email);
//        u.setPasswordHash("{hash}");
//        u.setFullName(fullName);
//        u.setPhone("+7701" + Math.abs(email.hashCode() % 10_000_000));
//        u.setRole(role);
//        u.setCreatedAt(now.minus(90, ChronoUnit.DAYS));
//        return userRepo.save(u);
//    }
//
//    private GymClass gymClass(String name, String type, String room, Instant start, int capacity) {
//        GymClass c = new GymClass();
//        c.setName(name);
//        c.setType(type);
//        c.setTrainerId(trainerId);
//        c.setStartTime(start);
//        c.setDurationMin(60);
//        c.setRoom(room);
//        c.setCapacity(capacity);
//        c.setStatus(start.isBefore(now) ? ClassStatus.FINISHED : ClassStatus.SCHEDULED);
//        return classRepo.save(c);
//    }
//
//    private void booking(User u, GymClass c, BookingStatus status) {
//        Booking b = new Booking();
//        b.setClientId(u.getId());
//        b.setClassId(c.getId());
//        b.setStatus(status);
//        b.setBookedAt(c.getStartTime().minus(1, ChronoUnit.DAYS));
//        bookingRepo.save(b);
//    }
//
//    private void membership(User u, Integer visitsLeft) {
//        LocalDate today = LocalDate.ofInstant(now, gymZone);
//        Membership m = new Membership();
//        m.setClientId(u.getId());
//        m.setPlanId(planId);
//        m.setStartDate(today.minusDays(5));
//        m.setEndDate(today.plusDays(20));
//        m.setVisitsLeft(visitsLeft);
//        m.setStatus(MembershipStatus.ACTIVE);
//        membershipRepo.save(m);
//    }
//
//    private void visit(User u, Instant at) {
//        Visit v = new Visit();
//        v.setUserId(u.getId());
//        v.setGate("main");
//        v.setCheckedInAt(at);
//        visitRepo.save(v);
//    }
//
//    private void metrics(User u, MetricType type, String unit, Instant start, double... values) {
//        Device d = new Device();
//        d.setUserId(u.getId());
//        d.setProvider("apple-health");
//        d.setName("Watch");
//        d.setStatus(DeviceStatus.CONNECTED);
//        d.setConnectedAt(start.minus(1, ChronoUnit.DAYS));
//        Long deviceId = deviceRepo.save(d).getId();
//        List<Metric> list = new java.util.ArrayList<>();
//        for (int i = 0; i < values.length; i++) {
//            Metric m = new Metric();
//            m.setUserId(u.getId());
//            m.setDeviceId(deviceId);
//            m.setType(type);
//            m.setValue(values[i]);
//            m.setUnit(unit);
//            m.setRecordedAt(start.plus(Duration.ofMinutes(5L * i)));
//            list.add(m);
//        }
//        metricRepo.saveAll(list);
//    }
//
//    private String local(Instant instant) {
//        return LocalDateTime.ofInstant(instant, gymZone).format(FMT);
//    }
//
//    /** Client with a membership, visits, a mix of past bookings with heart-rate data and one upcoming booking. */
//    private GymClass seedClient() {
//        membership(client, 7);
//        visit(client, now.minus(1, ChronoUnit.DAYS));
//        visit(client, now.minus(2, ChronoUnit.DAYS));
//        visit(client, now.minus(10, ChronoUnit.DAYS));
//        visit(client, now.minus(40, ChronoUnit.DAYS));
//
//        GymClass yoga = gymClass("Power Yoga", "yoga", "Hall A", now.minus(2, ChronoUnit.DAYS), 10);
//        booking(client, yoga, BookingStatus.ATTENDED);
//        metrics(client, MetricType.HEART_RATE, "bpm", yoga.getStartTime(), 120, 150);
//        metrics(client, MetricType.CALORIES, "kcal", yoga.getStartTime(), 100, 150);
//        // recorded exactly at the class end: outside [start, end)
//        metrics(client, MetricType.HEART_RATE, "bpm", yoga.getStartTime().plus(60, ChronoUnit.MINUTES), 199);
//
//        GymClass boxing = gymClass("Box Basics", "boxing", "Ring", now.minus(5, ChronoUnit.DAYS), 10);
//        booking(client, boxing, BookingStatus.NO_SHOW);
//        GymClass yoga2 = gymClass("Slow Yoga", "yoga", "Hall A", now.minus(6, ChronoUnit.DAYS), 10);
//        booking(client, yoga2, BookingStatus.CANCELLED);
//        return yoga;
//    }
//
//    // ---- tests
//
//    @Test
//    void client_contextHasMembershipVisitsBookingsScheduleAndClassStats() {
//        seedClient();
//        // attended, but no device data: left out of the class stats
//        GymClass silent = gymClass("Silent Yoga", "yoga", "Hall A", now.minus(4, ChronoUnit.DAYS), 10);
//        booking(client, silent, BookingStatus.ATTENDED);
//        GymClass pilates = gymClass("Evening Pilates", "pilates", "Hall B", now.plus(1, ChronoUnit.DAYS), 12);
//        booking(client, pilates, BookingStatus.BOOKED);
//        GymClass spin = gymClass("Open Spin", "cycling", "Hall C", now.plus(2, ChronoUnit.DAYS), 8);
//        gymClass("Far Future Yoga", "yoga", "Hall A", now.plus(8, ChronoUnit.DAYS), 10);
//
//        AssistantContext ctx = builder.build(new AuthUser(client.getId(), Role.CLIENT));
//
//        assertThat(ctx.role()).isEqualTo(Role.CLIENT);
//        assertThat(ctx.membership().visitsLeft()).isEqualTo(7);
//        assertThat(ctx.membership().status()).isEqualTo(MembershipStatus.ACTIVE);
//        assertThat(ctx.visits().total()).isEqualTo(3);
//        assertThat(ctx.visits().perWeek()).containsExactly(2, 1, 0, 0, 0);
//        assertThat(ctx.bookingsByType()).containsExactlyInAnyOrder(
//                new AssistantContext.TypeStats("boxing", 0, 1, 0),
//                new AssistantContext.TypeStats("yoga", 2, 0, 1));
//        assertThat(ctx.upcomingBookings()).extracting(AssistantContext.UpcomingBooking::name)
//                .containsExactly("Evening Pilates");
//        assertThat(ctx.schedule()).extracting(AssistantContext.ScheduledClass::name)
//                .containsExactly("Evening Pilates", "Open Spin");
//        assertThat(ctx.schedule().getFirst().freeSpots()).isEqualTo(11);
//        assertThat(ctx.schedule().getFirst().trainer()).isEqualTo("Dana Serikova");
//        assertThat(ctx.recentClasses()).singleElement().satisfies(c -> {
//            assertThat(c.name()).isEqualTo("Power Yoga");
//            assertThat(c.avgHeartRate()).isEqualTo(135);
//            assertThat(c.maxHeartRate()).isEqualTo(150);
//            assertThat(c.calories()).isEqualTo(250);
//        });
//
//        String text = ctx.toPromptText();
//        assertThat(text)
//                .contains("визитов осталось: 7")
//                .contains("yoga")
//                .contains(local(pilates.getStartTime()) + " Evening Pilates")
//                .contains(local(spin.getStartTime()) + " Open Spin")
//                .contains("пульс ср. 135")
//                .contains("макс. 150")
//                .doesNotContain("Far Future Yoga")
//                .doesNotContain("Silent Yoga")
//                .doesNotContain("199");
//    }
//
//    @Test
//    void context_excludesOtherUsersAndPersonalData() {
//        GymClass ownYoga = seedClient();
//        User other = user("bolat@example.com", "Bolat Other", Role.CLIENT);
//        membership(other, 99);
//        visit(other, now.minus(1, ChronoUnit.HOURS));
//        visit(other, now.minus(3, ChronoUnit.DAYS));
//        GymClass secret = gymClass("Secret Boxing", "kickboxing", "Ring", now.minus(3, ChronoUnit.DAYS), 10);
//        booking(other, secret, BookingStatus.ATTENDED);
//        metrics(other, MetricType.HEART_RATE, "bpm", secret.getStartTime(), 177);
//        GymClass shared = gymClass("Shared Spin", "cycling", "Hall C", now.plus(3, ChronoUnit.DAYS), 5);
//        booking(other, shared, BookingStatus.BOOKED);
//        // the other client's device data inside the caller's attended class window must not count
//        metrics(other, MetricType.HEART_RATE, "bpm", ownYoga.getStartTime().plus(10, ChronoUnit.MINUTES), 188);
//        metrics(other, MetricType.CALORIES, "kcal", ownYoga.getStartTime().plus(10, ChronoUnit.MINUTES), 999);
//
//        AssistantContext ctx = builder.build(new AuthUser(client.getId(), Role.CLIENT));
//        String text = ctx.toPromptText();
//
//        assertThat(ctx.visits().total()).isEqualTo(3);
//        assertThat(ctx.upcomingBookings()).isEmpty();
//        assertThat(ctx.bookingsByType()).extracting(AssistantContext.TypeStats::type)
//                .containsExactlyInAnyOrder("yoga", "boxing");
//        // the public schedule is shared data: the other client's seat is counted, nothing else of theirs shows
//        assertThat(ctx.schedule()).singleElement().satisfies(c -> {
//            assertThat(c.name()).isEqualTo("Shared Spin");
//            assertThat(c.freeSpots()).isEqualTo(4);
//        });
//        assertThat(ctx.recentClasses()).singleElement().satisfies(c -> {
//            assertThat(c.name()).isEqualTo("Power Yoga");
//            assertThat(c.avgHeartRate()).isEqualTo(135);
//            assertThat(c.maxHeartRate()).isEqualTo(150);
//            assertThat(c.calories()).isEqualTo(250);
//        });
//        assertThat(text)
//                .doesNotContain("Aruzhan").doesNotContain("Bekova").doesNotContain("aruzhan@example.com")
//                .doesNotContain(client.getPhone())
//                .doesNotContain("Bolat").doesNotContain("bolat@example.com")
//                .doesNotContain("Secret Boxing").doesNotContain("kickboxing")
//                .doesNotContain("99").doesNotContain("177").doesNotContain("188");
//    }
//
//    @Test
//    void trainer_contextHasScheduleOnly() {
//        seedClient();
//        GymClass pilates = gymClass("Evening Pilates", "pilates", "Hall B", now.plus(1, ChronoUnit.DAYS), 12);
//        booking(client, pilates, BookingStatus.BOOKED);
//
//        AssistantContext ctx = builder.build(new AuthUser(trainerUser.getId(), Role.TRAINER));
//
//        assertThat(ctx.role()).isEqualTo(Role.TRAINER);
//        assertThat(ctx.membership()).isNull();
//        assertThat(ctx.visits()).isNull();
//        assertThat(ctx.bookingsByType()).isEmpty();
//        assertThat(ctx.upcomingBookings()).isEmpty();
//        assertThat(ctx.recentClasses()).isEmpty();
//        assertThat(ctx.schedule()).extracting(AssistantContext.ScheduledClass::name)
//                .containsExactly("Evening Pilates");
//
//        String text = ctx.toPromptText();
//        assertThat(text)
//                .contains(local(pilates.getStartTime()) + " Evening Pilates")
//                .doesNotContain("Абонемент")
//                .doesNotContain("Визиты")
//                // the caller's own name never reaches the prompt, even as the trainer of a class
//                .doesNotContain("Dana").doesNotContain("Serikova").doesNotContain("dana.trainer@example.com");
//    }
//
//    @Test
//    void fallback_mentionsVisitsLeftOrNextClass_nonEmpty_evenForEmptyContext() {
//        seedClient();
//        GymClass nextYoga = gymClass("Sunrise Yoga", "yoga", "Hall A", now.plus(2, ChronoUnit.DAYS), 10);
//
//        String reply = fallback.reply(builder.build(new AuthUser(client.getId(), Role.CLIENT)), "Что посоветуешь?");
//
//        assertThat(reply)
//                .contains("7 визитов")
//                .contains("Sunrise Yoga")
//                .contains(local(nextYoga.getStartTime()))
//                .contains("3 раза")
//                .contains("недоступен");
//
//        jdbc.execute("TRUNCATE gym_classes, bookings, visits, memberships, metrics RESTART IDENTITY CASCADE");
//        AssistantContext empty = builder.build(new AuthUser(trainerUser.getId(), Role.TRAINER));
//        assertThat(empty.schedule()).isEmpty();
//        assertThat(fallback.reply(empty, "")).isNotBlank().contains("недоступен");
//        assertThat(fallback.reply(null, null)).isNotBlank();
//    }
//}
