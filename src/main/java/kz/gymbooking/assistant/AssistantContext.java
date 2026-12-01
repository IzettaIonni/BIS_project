package kz.gymbooking.assistant;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

import kz.gymbooking.domain.MembershipStatus;
import kz.gymbooking.domain.Role;

/**
 * Snapshot of the caller's own gym data plus the public schedule, for the assistant prompt and the fallback reply.
 * Times are local to the gym zone. Never holds the caller's name, email or phone, nor another user's data
 * (the schedule's free-spot counts and trainer names are public). Client-only parts are null or empty for
 * other roles.
 */
public record AssistantContext(
        Role role,
        LocalDateTime now,
        MembershipSnapshot membership,
        VisitSummary visits,
        List<TypeStats> bookingsByType,
        List<UpcomingBooking> upcomingBookings,
        List<ScheduledClass> schedule,
        List<AttendedClass> recentClasses) {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** visitsLeft null means unlimited. */
    public record MembershipSnapshot(MembershipStatus status, Integer visitsLeft, LocalDate startDate,
                                     LocalDate endDate) {
    }

    /** Visits in the last 30 days; perWeek[i] counts visits 7*i..7*i+6 days ago (the last bucket is shorter). */
    public record VisitSummary(int total, List<Integer> perWeek) {
    }

    /** Bookings of the last 30 days for one class type. */
    public record TypeStats(String type, int attended, int noShow, int cancelled) {
    }

    public record UpcomingBooking(String name, String type, LocalDateTime start, String room, String trainer) {
    }

    public record ScheduledClass(String name, String type, LocalDateTime start, String trainer, int freeSpots) {
    }

    /** Device data over [start, end) of the class; a value is null when there is no data for it. */
    public record AttendedClass(String name, String type, LocalDateTime start, Integer avgHeartRate,
                                Integer maxHeartRate, Integer calories) {
    }

    public AssistantContext {
        bookingsByType = List.copyOf(bookingsByType);
        upcomingBookings = List.copyOf(upcomingBookings);
        schedule = List.copyOf(schedule);
        recentClasses = List.copyOf(recentClasses);
    }

    /** Context with the schedule only, as for roles without client data. */
    public static AssistantContext scheduleOnly(Role role, LocalDateTime now, List<ScheduledClass> schedule) {
        return new AssistantContext(role, now, null, null, List.of(), List.of(), schedule, List.of());
    }

    /** Compact plain text for the model; sections without data are left out. */
    public String toPromptText() {
        StringBuilder sb = new StringBuilder();
        sb.append("Сейчас (время зала): ").append(format(now)).append(", ").append(now.getDayOfWeek()).append('\n');
        sb.append("Роль: ").append(role).append('\n');
        if (role == Role.CLIENT) {
            appendClientSections(sb);
        }
        if (!schedule.isEmpty()) {
            sb.append("Расписание на 7 дней (ближайшие занятия):\n");
            for (ScheduledClass c : schedule) {
                sb.append("- ").append(format(c.start())).append(' ').append(clean(c.name()))
                        .append(" (").append(clean(c.type())).append("), тренер: ").append(clean(c.trainer()))
                        .append(", свободных мест: ").append(c.freeSpots()).append('\n');
            }
        } else {
            sb.append("Расписание на 7 дней: занятий нет\n");
        }
        return sb.toString().strip();
    }

    private void appendClientSections(StringBuilder sb) {
        if (membership == null) {
            sb.append("Абонемент: нет действующего\n");
        } else {
            sb.append("Абонемент: ").append(membership.status())
                    .append(", визитов осталось: ")
                    .append(membership.visitsLeft() == null ? "без ограничений" : membership.visitsLeft())
                    .append(", действует с ").append(membership.startDate())
                    .append(" по ").append(membership.endDate()).append('\n');
        }
        if (visits != null) {
            sb.append("Визиты за 30 дней: ").append(visits.total())
                    .append("; по неделям, от текущей назад: ")
                    .append(visits.perWeek().stream().map(String::valueOf).collect(Collectors.joining(", ")))
                    .append('\n');
        }
        if (!bookingsByType.isEmpty()) {
            sb.append("Брони за 30 дней по типам занятий:\n");
            for (TypeStats t : bookingsByType) {
                sb.append("- ").append(clean(t.type())).append(": посетил ").append(t.attended())
                        .append(", не пришёл ").append(t.noShow())
                        .append(", отменил ").append(t.cancelled()).append('\n');
            }
        }
        if (!upcomingBookings.isEmpty()) {
            sb.append("Мои предстоящие брони:\n");
            for (UpcomingBooking b : upcomingBookings) {
                sb.append("- ").append(format(b.start())).append(' ').append(clean(b.name()))
                        .append(" (").append(clean(b.type())).append("), зал: ").append(clean(b.room()))
                        .append(", тренер: ").append(clean(b.trainer())).append('\n');
            }
        }
        if (!recentClasses.isEmpty()) {
            sb.append("Последние посещённые занятия (данные устройства):\n");
            for (AttendedClass c : recentClasses) {
                sb.append("- ").append(format(c.start())).append(' ').append(clean(c.name()))
                        .append(" (").append(clean(c.type())).append("): ");
                if (c.avgHeartRate() == null && c.calories() == null) {
                    sb.append("нет данных");
                } else {
                    if (c.avgHeartRate() != null) {
                        sb.append("пульс ср. ").append(c.avgHeartRate())
                                .append(", макс. ").append(c.maxHeartRate());
                    }
                    if (c.calories() != null) {
                        sb.append(c.avgHeartRate() != null ? ", " : "").append("калории ").append(c.calories());
                    }
                }
                sb.append('\n');
            }
        }
    }

    static String format(LocalDateTime time) {
        return time.format(TIME);
    }

    /** Free-text fields stay on one line so they cannot reshape the summary. */
    private static String clean(String value) {
        return value == null ? "-" : value.replaceAll("\\s+", " ").strip();
    }
}
