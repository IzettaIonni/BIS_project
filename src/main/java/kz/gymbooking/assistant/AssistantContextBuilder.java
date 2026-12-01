package kz.gymbooking.assistant;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import kz.gymbooking.assistant.AssistantContext.AttendedClass;
import kz.gymbooking.assistant.AssistantContext.MembershipSnapshot;
import kz.gymbooking.assistant.AssistantContext.ScheduledClass;
import kz.gymbooking.assistant.AssistantContext.TypeStats;
import kz.gymbooking.assistant.AssistantContext.UpcomingBooking;
import kz.gymbooking.assistant.AssistantContext.VisitSummary;
import kz.gymbooking.domain.Booking;
import kz.gymbooking.domain.BookingStatus;
import kz.gymbooking.domain.ClassStatus;
import kz.gymbooking.domain.GymClass;
import kz.gymbooking.domain.Membership;
import kz.gymbooking.domain.MembershipStatus;
import kz.gymbooking.domain.MetricType;
import kz.gymbooking.domain.Role;
import kz.gymbooking.domain.User;
import kz.gymbooking.domain.Visit;
import kz.gymbooking.repository.BookingRepository;
import kz.gymbooking.repository.ClassFilter;
import kz.gymbooking.repository.GymClassRepository;
import kz.gymbooking.repository.MembershipRepository;
import kz.gymbooking.repository.MetricRepository;
import kz.gymbooking.repository.MetricStats;
import kz.gymbooking.repository.TrainerRepository;
import kz.gymbooking.repository.UserRepository;
import kz.gymbooking.repository.VisitRepository;
import kz.gymbooking.security.AuthUser;
import kz.gymbooking.service.MembershipService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Builds the caller's {@link AssistantContext}; every query is keyed by the caller's id or is the public schedule. */
@Component
public class AssistantContextBuilder {

    static final Duration HISTORY = Duration.ofDays(30);
    static final Duration SCHEDULE_AHEAD = Duration.ofDays(7);
    /** How far back to look for the last attended classes. */
    static final Duration ATTENDED_LOOKBACK = Duration.ofDays(90);
    static final int SCHEDULE_SIZE = 10;
    static final int UPCOMING_SIZE = 10;
    static final int RECENT_CLASSES = 5;
    /** Upper bound on visits read for the 30-day summary; far above any real attendance. */
    private static final int MAX_VISITS = 1000;
    /** Rows read to find SCHEDULED_SIZE scheduled classes when some in the window are cancelled. */
    private static final int SCHEDULE_SCAN = 50;
    /** Shown instead of the caller's own name when they are the trainer of a listed class. */
    private static final String SELF = "вы";

    private final GymClassRepository classes;
    private final BookingRepository bookings;
    private final VisitRepository visits;
    private final MetricRepository metrics;
    private final MembershipRepository memberships;
    private final MembershipService membershipService;
    private final TrainerRepository trainers;
    private final UserRepository users;
    private final Clock clock;
    private final ZoneId gymZone;

    public AssistantContextBuilder(GymClassRepository classes, BookingRepository bookings, VisitRepository visits,
                                   MetricRepository metrics, MembershipRepository memberships,
                                   MembershipService membershipService, TrainerRepository trainers,
                                   UserRepository users, Clock clock, ZoneId gymZone) {
        this.classes = classes;
        this.bookings = bookings;
        this.visits = visits;
        this.metrics = metrics;
        this.memberships = memberships;
        this.membershipService = membershipService;
        this.trainers = trainers;
        this.users = users;
        this.clock = clock;
        this.gymZone = gymZone;
    }

    @Transactional(readOnly = true)
    public AssistantContext build(AuthUser user) {
        Instant now = clock.instant();
        Map<Long, String> trainerNames = new HashMap<>();
        Function<Long, String> trainerName = id -> trainerNames.computeIfAbsent(id, k -> trainerName(k, user.id()));
        List<ScheduledClass> schedule = schedule(now, trainerName);
        if (user.role() != Role.CLIENT) {
            return AssistantContext.scheduleOnly(user.role(), local(now), schedule);
        }
        Long clientId = user.id();
        return new AssistantContext(user.role(), local(now), membership(clientId), visitSummary(clientId, now),
                bookingsByType(clientId, now), upcoming(clientId, now, trainerName), schedule,
                recentClasses(clientId, now));
    }

    private MembershipSnapshot membership(Long clientId) {
        LocalDate today = membershipService.today();
        Optional<Membership> current = membershipService.findUsable(clientId, today).or(() ->
                memberships.findByClientIdAndStatusIn(clientId, Set.of(MembershipStatus.ACTIVE, MembershipStatus.FROZEN))
                        .stream().filter(m -> !m.getEndDate().isBefore(today)).findFirst());
        return current.map(m -> new MembershipSnapshot(m.getStatus(), m.getVisitsLeft(), m.getStartDate(),
                m.getEndDate())).orElse(null);
    }

    private VisitSummary visitSummary(Long clientId, Instant now) {
        List<Visit> recent = visits.search(clientId, now.minus(HISTORY), null, MAX_VISITS, 0).items();
        int weeks = (int) ((HISTORY.toDays() + 6) / 7);
        int[] perWeek = new int[weeks];
        for (Visit v : recent) {
            long daysAgo = Math.max(0, Duration.between(v.getCheckedInAt(), now).toDays());
            perWeek[(int) Math.min(weeks - 1, daysAgo / 7)]++;
        }
        return new VisitSummary(recent.size(), Arrays.stream(perWeek).boxed().toList());
    }

    private List<TypeStats> bookingsByType(Long clientId, Instant now) {
        List<Booking> past = bookings.findByClientIdAndClassStartBetween(clientId, now.minus(HISTORY), now);
        Map<Long, GymClass> byId = classesById(past);
        Map<String, int[]> counts = new TreeMap<>();
        for (Booking b : past) {
            int slot = switch (b.getStatus()) {
                case ATTENDED -> 0;
                case NO_SHOW -> 1;
                case CANCELLED -> 2;
                case BOOKED -> -1; // class not yet marked finished
            };
            GymClass c = byId.get(b.getClassId());
            if (slot >= 0 && c != null) {
                counts.computeIfAbsent(c.getType(), k -> new int[3])[slot]++;
            }
        }
        return counts.entrySet().stream()
                .map(e -> new TypeStats(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2]))
                .toList();
    }

    private List<UpcomingBooking> upcoming(Long clientId, Instant now, Function<Long, String> trainerName) {
        List<Booking> own = bookings.searchByClient(clientId, BookingStatus.BOOKED, true, now,
                UPCOMING_SIZE, 0).items();
        Map<Long, GymClass> byId = classesById(own);
        return own.stream().map(b -> byId.get(b.getClassId())).filter(Objects::nonNull)
                .map(c -> new UpcomingBooking(c.getName(), c.getType(), local(c.getStartTime()), c.getRoom(),
                        trainerName.apply(c.getTrainerId())))
                .toList();
    }

    private List<ScheduledClass> schedule(Instant now, Function<Long, String> trainerName) {
        ClassFilter window = new ClassFilter(now, now.plus(SCHEDULE_AHEAD), null, null, false);
        return classes.search(window, SCHEDULE_SCAN, 0).items().stream()
                .filter(c -> c.getStatus() == ClassStatus.SCHEDULED)
                .limit(SCHEDULE_SIZE)
                .map(c -> new ScheduledClass(c.getName(), c.getType(), local(c.getStartTime()),
                        trainerName.apply(c.getTrainerId()),
                        (int) Math.max(0, c.getCapacity() - bookings.countActiveByClassId(c.getId()))))
                .toList();
    }

    /** The last RECENT_CLASSES attended classes, newest first, without those that have no device data. */
    private List<AttendedClass> recentClasses(Long clientId, Instant now) {
        List<GymClass> attended = classes.findAttendedByClient(clientId, now.minus(ATTENDED_LOOKBACK), now);
        List<GymClass> last = attended.subList(Math.max(0, attended.size() - RECENT_CLASSES), attended.size());
        List<AttendedClass> result = new ArrayList<>();
        List<GymClass> newestFirst = new ArrayList<>(last);
        Collections.reverse(newestFirst);
        for (GymClass c : newestFirst) {
            MetricStats hr = metrics.stats(clientId, MetricType.HEART_RATE, c.getStartTime(), c.endTime());
            MetricStats kcal = metrics.stats(clientId, MetricType.CALORIES, c.getStartTime(), c.endTime());
            boolean hasHr = hr.count() > 0;
            if (!hasHr && kcal.count() == 0) {
                continue; // no device data for this class
            }
            result.add(new AttendedClass(c.getName(), c.getType(), local(c.getStartTime()),
                    hasHr ? round(hr.avg()) : null, hasHr ? round(hr.max()) : null,
                    kcal.count() > 0 ? round(kcal.sum()) : null));
        }
        return result;
    }

    private Map<Long, GymClass> classesById(List<Booking> list) {
        if (list.isEmpty()) {
            return Map.of();
        }
        return classes.findAllByIdIn(list.stream().map(Booking::getClassId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(GymClass::getId, Function.identity()));
    }

    /** Trainer names are public; the caller's own name is replaced so it never enters the context. */
    private String trainerName(Long trainerId, Long callerId) {
        return trainers.findById(trainerId)
                .map(t -> t.getUserId().equals(callerId) ? SELF
                        : users.findById(t.getUserId()).map(User::getFullName).orElse(null))
                .orElse(null);
    }

    private LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, gymZone);
    }

    private static Integer round(Double value) {
        return value == null ? null : (int) Math.round(value);
    }
}
