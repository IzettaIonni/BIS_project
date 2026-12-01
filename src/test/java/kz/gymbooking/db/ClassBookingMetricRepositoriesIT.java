package kz.gymbooking.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import kz.gymbooking.domain.Booking;
import kz.gymbooking.domain.BookingStatus;
import kz.gymbooking.domain.ClassStatus;
import kz.gymbooking.domain.Device;
import kz.gymbooking.domain.DeviceStatus;
import kz.gymbooking.domain.GymClass;
import kz.gymbooking.domain.Metric;
import kz.gymbooking.domain.MetricType;
import kz.gymbooking.domain.Role;
import kz.gymbooking.domain.Trainer;
import kz.gymbooking.domain.User;
import kz.gymbooking.repository.BookingRepository;
import kz.gymbooking.repository.ClassFilter;
import kz.gymbooking.repository.DeviceRepository;
import kz.gymbooking.repository.GymClassRepository;
import kz.gymbooking.repository.MetricRepository;
import kz.gymbooking.repository.MetricStats;
import kz.gymbooking.repository.Page;
import kz.gymbooking.repository.TrainerRepository;
import kz.gymbooking.repository.UserRepository;
import kz.gymbooking.support.DatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

class ClassBookingMetricRepositoriesIT extends DatabaseTest {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired UserRepository userRepo;
    @Autowired TrainerRepository trainerRepo;
    @Autowired DeviceRepository deviceRepo;
    @Autowired GymClassRepository classRepo;
    @Autowired BookingRepository bookingRepo;
    @Autowired MetricRepository metricRepo;

    private Long trainer1;
    private Long trainer2;
    private User client;
    private User other;

    @BeforeEach
    void fixtures() {
        trainer1 = trainer("t1@example.com");
        trainer2 = trainer("t2@example.com");
        client = user("c1@example.com", Role.CLIENT);
        other = user("c2@example.com", Role.CLIENT);
    }

    private User user(String email, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash("{hash}");
        u.setFullName(email);
        u.setRole(role);
        u.setCreatedAt(T0);
        return userRepo.save(u);
    }

    private Long trainer(String email) {
        Trainer t = new Trainer();
        t.setUserId(user(email, Role.TRAINER).getId());
        t.setSpecializations(List.of("yoga"));
        return trainerRepo.save(t).getId();
    }

    private GymClass gymClass(Long trainerId, String type, String room, Instant start, int minutes, int capacity) {
        GymClass c = new GymClass();
        c.setName(type + " class");
        c.setType(type);
        c.setTrainerId(trainerId);
        c.setStartTime(start);
        c.setDurationMin(minutes);
        c.setRoom(room);
        c.setCapacity(capacity);
        c.setStatus(ClassStatus.SCHEDULED);
        return classRepo.save(c);
    }

    private Booking booking(User u, GymClass c, BookingStatus status) {
        return booking(u, c, status, null);
    }

    private Booking booking(User u, GymClass c, BookingStatus status, UUID key) {
        Booking b = new Booking();
        b.setClientId(u.getId());
        b.setClassId(c.getId());
        b.setStatus(status);
        b.setBookedAt(T0);
        b.setIdempotencyKey(key);
        return bookingRepo.save(b);
    }

    private ClassFilter filter(Instant from, Instant to, Long trainerId, String type, boolean onlyAvailable) {
        return new ClassFilter(from, to, trainerId, type, onlyAvailable);
    }

    // ---- classes

    @Test
    void classSearch_filters() {
        GymClass yoga = gymClass(trainer1, "yoga", "A", T0.plus(1, ChronoUnit.DAYS), 60, 10);
        GymClass box = gymClass(trainer2, "boxing", "B", T0.plus(2, ChronoUnit.DAYS), 60, 10);
        GymClass late = gymClass(trainer1, "yoga", "A", T0.plus(3, ChronoUnit.DAYS), 60, 10);

        assertThat(classRepo.search(filter(null, null, null, null, false), 10, 0).items())
                .extracting(GymClass::getId).containsExactly(yoga.getId(), box.getId(), late.getId());
        assertThat(classRepo.search(filter(box.getStartTime(), late.getStartTime(), null, null, false), 10, 0).items())
                .extracting(GymClass::getId).containsExactly(box.getId());
        assertThat(classRepo.search(filter(null, null, trainer1, null, false), 10, 0).items())
                .extracting(GymClass::getId).containsExactly(yoga.getId(), late.getId());
        assertThat(classRepo.search(filter(null, null, null, "boxing", false), 10, 0).items())
                .extracting(GymClass::getId).containsExactly(box.getId());
    }

    @Test
    void classSearch_onlyAvailable_excludesFullAndNonScheduled() {
        GymClass full = gymClass(trainer1, "yoga", "A", T0.plus(1, ChronoUnit.DAYS), 60, 1);
        GymClass free = gymClass(trainer1, "yoga", "A", T0.plus(2, ChronoUnit.DAYS), 60, 2);
        GymClass cancelled = gymClass(trainer1, "yoga", "A", T0.plus(3, ChronoUnit.DAYS), 60, 5);
        cancelled.setStatus(ClassStatus.CANCELLED);
        classRepo.save(cancelled);
        booking(client, full, BookingStatus.BOOKED);
        booking(client, free, BookingStatus.BOOKED);
        booking(other, free, BookingStatus.CANCELLED);

        Page<GymClass> page = classRepo.search(filter(null, null, null, null, true), 10, 0);
        assertThat(page.items()).extracting(GymClass::getId).containsExactly(free.getId());
        assertThat(page.total()).isEqualTo(1);
        assertThat(classRepo.search(filter(null, null, null, null, false), 10, 0).total()).isEqualTo(3);
    }

    @Test
    void classSearch_pages() {
        for (int i = 0; i < 5; i++) {
            gymClass(trainer1, "yoga", "A", T0.plus(i + 1, ChronoUnit.DAYS), 60, 10);
        }
        Page<GymClass> page = classRepo.search(filter(null, null, null, null, false), 2, 2);
        assertThat(page.total()).isEqualTo(5);
        assertThat(page.items()).hasSize(2);
        assertThat(page.items().get(0).getStartTime()).isEqualTo(T0.plus(3, ChronoUnit.DAYS));
    }

    @Test
    void findOverlapping_trainerOrRoom_excludingSelf() {
        GymClass base = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        Instant end = T0.plus(60, ChronoUnit.MINUTES);

        // same trainer, different room: overlaps via trainer
        assertThat(classRepo.findOverlapping(trainer1, "Z", T0.plusSeconds(1800), T0.plusSeconds(5400), null))
                .extracting(GymClass::getId).containsExactly(base.getId());
        // other trainer, same room: overlaps via room
        assertThat(classRepo.findOverlapping(trainer2, "A", T0.plusSeconds(1800), T0.plusSeconds(5400), null))
                .extracting(GymClass::getId).containsExactly(base.getId());
        // other trainer and room: no overlap
        assertThat(classRepo.findOverlapping(trainer2, "Z", T0, end, null)).isEmpty();
        // adjacent intervals do not overlap
        assertThat(classRepo.findOverlapping(trainer1, "A", end, end.plusSeconds(3600), null)).isEmpty();
        assertThat(classRepo.findOverlapping(trainer1, "A", T0.minusSeconds(3600), T0, null)).isEmpty();
        // excluding itself
        assertThat(classRepo.findOverlapping(trainer1, "A", T0, end, base.getId())).isEmpty();
    }

    @Test
    void findOverlapping_ignoresNonScheduled() {
        GymClass base = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        base.setStatus(ClassStatus.CANCELLED);
        classRepo.save(base);

        assertThat(classRepo.findOverlapping(trainer1, "A", T0, T0.plusSeconds(3600), null)).isEmpty();
    }

    @Test
    void findScheduledEndedBefore() {
        GymClass ended = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        gymClass(trainer1, "yoga", "A", T0.plus(2, ChronoUnit.HOURS), 60, 10);
        GymClass endedCancelled = gymClass(trainer2, "yoga", "B", T0, 60, 10);
        endedCancelled.setStatus(ClassStatus.CANCELLED);
        classRepo.save(endedCancelled);

        assertThat(classRepo.findScheduledEndedBefore(T0.plus(90, ChronoUnit.MINUTES)))
                .extracting(GymClass::getId).containsExactly(ended.getId());
        // strictly before: a class ending exactly at the instant has not yet ended
        assertThat(classRepo.findScheduledEndedBefore(T0.plus(60, ChronoUnit.MINUTES))).isEmpty();
        assertThat(classRepo.findScheduledEndedBefore(T0.plus(61, ChronoUnit.MINUTES))).hasSize(1);
    }

    @Test
    void findByIdForUpdate_returnsRow() {
        GymClass c = gymClass(trainer1, "yoga", "A", T0, 60, 10);

        assertThat(classRepo.findByIdForUpdate(c.getId())).get().extracting(GymClass::getName).isEqualTo("yoga class");
        assertThat(classRepo.findByIdForUpdate(999_999L)).isEmpty();
    }

    @Test
    void findAllByIdIn() {
        GymClass a = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        gymClass(trainer1, "yoga", "A", T0.plus(1, ChronoUnit.DAYS), 60, 10);
        GymClass c = gymClass(trainer1, "yoga", "A", T0.plus(2, ChronoUnit.DAYS), 60, 10);

        assertThat(classRepo.findAllByIdIn(List.of(a.getId(), c.getId()))).extracting(GymClass::getId)
                .containsExactlyInAnyOrder(a.getId(), c.getId());
        assertThat(classRepo.findAllByIdIn(List.of())).isEmpty();
    }

    @Test
    void exclusion_rejectsOverlappingScheduledClassesForSameTrainer() {
        gymClass(trainer1, "yoga", "A", T0, 60, 10);

        assertThatThrownBy(() -> gymClass(trainer1, "yoga", "B", T0.plusSeconds(1800), 60, 10))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void exclusion_rejectsOverlappingScheduledClassesForSameRoom() {
        gymClass(trainer1, "yoga", "A", T0, 60, 10);

        assertThatThrownBy(() -> gymClass(trainer2, "yoga", "A", T0.plusSeconds(1800), 60, 10))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void exclusion_ignoresCancelledClasses() {
        GymClass first = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        first.setStatus(ClassStatus.CANCELLED);
        classRepo.save(first);

        GymClass second = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        assertThat(second.getId()).isNotNull();
    }

    // ---- bookings

    @Test
    void partialUnique_secondActiveBookingRejected_butAllowedAfterCancel() {
        GymClass c = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        Booking first = booking(client, c, BookingStatus.BOOKED);

        assertThatThrownBy(() -> booking(client, c, BookingStatus.BOOKED))
                .isInstanceOf(DataIntegrityViolationException.class);

        first.setStatus(BookingStatus.CANCELLED);
        first.setCancelledAt(T0);
        bookingRepo.save(first);
        assertThat(booking(client, c, BookingStatus.BOOKED).getId()).isNotNull();
    }

    @Test
    void idempotencyKeyUniquePerClient() {
        GymClass c1 = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        GymClass c2 = gymClass(trainer1, "yoga", "A", T0.plus(1, ChronoUnit.DAYS), 60, 10);
        UUID key = UUID.randomUUID();
        Booking b = booking(client, c1, BookingStatus.BOOKED, key);

        assertThatThrownBy(() -> booking(client, c2, BookingStatus.BOOKED, key))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(booking(other, c2, BookingStatus.BOOKED, key).getId()).isNotNull();
        assertThat(bookingRepo.findByClientIdAndIdempotencyKey(client.getId(), key)).get()
                .extracting(Booking::getId).isEqualTo(b.getId());
        assertThat(bookingRepo.findByClientIdAndIdempotencyKey(client.getId(), UUID.randomUUID())).isEmpty();
    }

    @Test
    void countActiveByClassId_countsBookedAndAttendedOnly() {
        GymClass c = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        User third = user("c3@example.com", Role.CLIENT);
        User fourth = user("c4@example.com", Role.CLIENT);
        booking(client, c, BookingStatus.BOOKED);
        booking(other, c, BookingStatus.ATTENDED);
        booking(third, c, BookingStatus.CANCELLED);
        booking(fourth, c, BookingStatus.NO_SHOW);

        assertThat(bookingRepo.countActiveByClassId(c.getId())).isEqualTo(2);
        assertThat(bookingRepo.countActiveByClassId(999_999L)).isZero();
    }

    @Test
    void activeAndByClassLookups() {
        GymClass c = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        Booking cancelled = booking(client, c, BookingStatus.CANCELLED);
        Booking active = booking(client, c, BookingStatus.BOOKED);
        Booking attended = booking(other, c, BookingStatus.ATTENDED);

        assertThat(bookingRepo.findById(active.getId())).isPresent();
        assertThat(bookingRepo.findActiveByClientIdAndClassId(client.getId(), c.getId())).get()
                .extracting(Booking::getId).isEqualTo(active.getId());
        assertThat(bookingRepo.findActiveByClientIdAndClassId(other.getId(), c.getId())).isEmpty();
        assertThat(bookingRepo.findByClassId(c.getId())).extracting(Booking::getId)
                .containsExactly(cancelled.getId(), active.getId(), attended.getId());
        assertThat(bookingRepo.findByClassIdAndStatus(c.getId(), BookingStatus.BOOKED)).extracting(Booking::getId)
                .containsExactly(active.getId());
    }

    @Test
    void searchByClient_statusUpcomingAndPaging() {
        GymClass past = gymClass(trainer1, "yoga", "A", T0.minus(2, ChronoUnit.DAYS), 60, 10);
        GymClass soon = gymClass(trainer1, "yoga", "A", T0.plus(1, ChronoUnit.DAYS), 60, 10);
        GymClass later = gymClass(trainer1, "yoga", "A", T0.plus(2, ChronoUnit.DAYS), 60, 10);
        Booking bPast = booking(client, past, BookingStatus.ATTENDED);
        Booking bSoon = booking(client, soon, BookingStatus.BOOKED);
        Booking bLater = booking(client, later, BookingStatus.CANCELLED);
        booking(other, soon, BookingStatus.BOOKED);

        assertThat(bookingRepo.searchByClient(client.getId(), null, null, T0, 10, 0).items())
                .extracting(Booking::getId).containsExactly(bPast.getId(), bSoon.getId(), bLater.getId());
        assertThat(bookingRepo.searchByClient(client.getId(), BookingStatus.BOOKED, null, T0, 10, 0).items())
                .extracting(Booking::getId).containsExactly(bSoon.getId());
        assertThat(bookingRepo.searchByClient(client.getId(), null, true, T0, 10, 0).items())
                .extracting(Booking::getId).containsExactly(bSoon.getId(), bLater.getId());
        assertThat(bookingRepo.searchByClient(client.getId(), null, false, T0, 10, 0).items())
                .extracting(Booking::getId).containsExactly(bPast.getId());
        Page<Booking> page = bookingRepo.searchByClient(client.getId(), null, null, T0, 1, 1);
        assertThat(page.total()).isEqualTo(3);
        assertThat(page.items()).extracting(Booking::getId).containsExactly(bSoon.getId());
    }

    @Test
    void findBookedByClientWithClassStartBetween() {
        GymClass in = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        GymClass out = gymClass(trainer1, "yoga", "A", T0.plus(1, ChronoUnit.DAYS), 60, 10);
        GymClass inAttended = gymClass(trainer2, "yoga", "B", T0.plusSeconds(600), 30, 10);
        Booking b = booking(client, in, BookingStatus.BOOKED);
        booking(client, out, BookingStatus.BOOKED);
        booking(client, inAttended, BookingStatus.ATTENDED);
        booking(other, in, BookingStatus.BOOKED);

        assertThat(bookingRepo.findBookedByClientWithClassStartBetween(
                client.getId(), T0.minusSeconds(60), T0.plus(1, ChronoUnit.HOURS)))
                .extracting(Booking::getId).containsExactly(b.getId());
    }

    @Test
    void findByClientIdAndClassStartBetween_anyStatus_halfOpen() {
        GymClass c1 = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        GymClass c2 = gymClass(trainer1, "yoga", "A", T0.plus(1, ChronoUnit.DAYS), 60, 10);
        GymClass c3 = gymClass(trainer1, "yoga", "A", T0.plus(2, ChronoUnit.DAYS), 60, 10);
        Booking b1 = booking(client, c1, BookingStatus.ATTENDED);
        Booking b2 = booking(client, c2, BookingStatus.CANCELLED);
        booking(client, c3, BookingStatus.BOOKED);
        booking(other, c1, BookingStatus.BOOKED);

        assertThat(bookingRepo.findByClientIdAndClassStartBetween(client.getId(), T0, c3.getStartTime()))
                .extracting(Booking::getId).containsExactly(b1.getId(), b2.getId());
    }

    @Test
    void findAttendedByClient_onlyAttended() {
        GymClass c1 = gymClass(trainer1, "yoga", "A", T0, 60, 10);
        GymClass c2 = gymClass(trainer1, "yoga", "A", T0.plus(1, ChronoUnit.DAYS), 60, 10);
        GymClass c3 = gymClass(trainer1, "yoga", "A", T0.plus(2, ChronoUnit.DAYS), 60, 10);
        GymClass c4 = gymClass(trainer1, "yoga", "A", T0.plus(3, ChronoUnit.DAYS), 60, 10);
        booking(client, c1, BookingStatus.ATTENDED);
        booking(client, c2, BookingStatus.BOOKED);
        booking(client, c3, BookingStatus.ATTENDED);
        booking(other, c4, BookingStatus.ATTENDED);
        booking(client, c4, BookingStatus.NO_SHOW);

        assertThat(classRepo.findAttendedByClient(client.getId(), T0, c3.getStartTime().plusSeconds(1)))
                .extracting(GymClass::getId).containsExactly(c1.getId(), c3.getId());
        // [from, to): a class starting exactly at `to` is excluded
        assertThat(classRepo.findAttendedByClient(client.getId(), T0, c3.getStartTime()))
                .extracting(GymClass::getId).containsExactly(c1.getId());
    }

    // ---- metrics

    private Device device(User u) {
        Device d = new Device();
        d.setUserId(u.getId());
        d.setProvider("p");
        d.setName("watch");
        d.setStatus(DeviceStatus.CONNECTED);
        return deviceRepo.save(d);
    }

    private Metric metric(Device d, MetricType type, double value, Instant at) {
        Metric m = new Metric();
        m.setUserId(d.getUserId());
        m.setDeviceId(d.getId());
        m.setType(type);
        m.setValue(value);
        m.setUnit("u");
        m.setRecordedAt(at);
        return m;
    }

    @Test
    void metricSearch_boundaries() {
        Device d = device(client);
        Instant from = T0;
        Instant to = T0.plus(1, ChronoUnit.HOURS);
        metricRepo.saveAll(List.of(
                metric(d, MetricType.HEART_RATE, 1, from.minusSeconds(1)),
                metric(d, MetricType.HEART_RATE, 2, from),
                metric(d, MetricType.HEART_RATE, 3, to.minusSeconds(1)),
                metric(d, MetricType.HEART_RATE, 4, to),
                metric(d, MetricType.STEPS, 5, from.plusSeconds(1))));

        assertThat(metricRepo.search(client.getId(), MetricType.HEART_RATE, from, to))
                .extracting(Metric::getValue).containsExactly(2.0, 3.0);
        assertThat(metricRepo.search(client.getId(), null, from, to))
                .extracting(Metric::getValue).containsExactly(2.0, 5.0, 3.0);
        assertThat(metricRepo.search(client.getId(), MetricType.HEART_RATE, null, null)).hasSize(4);
        assertThat(metricRepo.search(other.getId(), null, null, null)).isEmpty();
    }

    @Test
    void stats_avgMaxSumCount() {
        Device d = device(client);
        metricRepo.saveAll(List.of(
                metric(d, MetricType.HEART_RATE, 100, T0),
                metric(d, MetricType.HEART_RATE, 140, T0.plusSeconds(60)),
                metric(d, MetricType.HEART_RATE, 120, T0.plusSeconds(120)),
                metric(d, MetricType.HEART_RATE, 999, T0.plusSeconds(180)),
                metric(d, MetricType.STEPS, 7, T0.plusSeconds(10))));

        MetricStats s = metricRepo.stats(client.getId(), MetricType.HEART_RATE, T0, T0.plusSeconds(180));
        assertThat(s.count()).isEqualTo(3);
        assertThat(s.avg()).isEqualTo(120.0);
        assertThat(s.max()).isEqualTo(140.0);
        assertThat(s.sum()).isEqualTo(360.0);

        MetricStats none = metricRepo.stats(client.getId(), MetricType.CALORIES, T0, T0.plusSeconds(180));
        assertThat(none.count()).isZero();
        assertThat(none.avg()).isNull();
        assertThat(none.max()).isNull();
        assertThat(none.sum()).isNull();
    }
}
