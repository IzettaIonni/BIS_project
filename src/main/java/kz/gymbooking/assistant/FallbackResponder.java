package kz.gymbooking.assistant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import kz.gymbooking.assistant.AssistantContext.MembershipSnapshot;
import kz.gymbooking.assistant.AssistantContext.ScheduledClass;
import kz.gymbooking.assistant.AssistantContext.TypeStats;
import kz.gymbooking.assistant.AssistantContext.UpcomingBooking;
import kz.gymbooking.domain.MembershipStatus;
import kz.gymbooking.domain.Role;
import org.springframework.stereotype.Component;

/** Rule-based Russian reply from the same context, used when the model is unavailable. Never empty, never throws. */
@Component
public class FallbackResponder {

    static final String UNAVAILABLE =
            "ИИ-ассистент сейчас недоступен, поэтому это краткий автоматический ответ — попробуйте спросить позже.";

    /** The question is not interpreted: the reply is the same short summary for any question. */
    public String reply(AssistantContext ctx, String question) {
        if (ctx == null) {
            return UNAVAILABLE;
        }
        try {
            List<String> sentences = new ArrayList<>();
            if (ctx.role() == Role.CLIENT) {
                sentences.add(membership(ctx.membership()));
            }
            nextClass(ctx).ifPresent(sentences::add);
            if (ctx.visits() != null) {
                int n = ctx.visits().total();
                sentences.add(n == 0 ? "За последние 30 дней вы ещё не были в зале."
                        : "За последние 30 дней вы были в зале " + n + " " + plural(n, "раз", "раза", "раз") + ".");
            }
            sentences.add(UNAVAILABLE);
            return String.join(" ", sentences);
        } catch (RuntimeException e) {
            return UNAVAILABLE;
        }
    }

    private static String membership(MembershipSnapshot m) {
        if (m == null) {
            return "Сейчас у вас нет действующего абонемента — его можно оформить в разделе абонементов.";
        }
        if (m.status() == MembershipStatus.FROZEN) {
            return "Ваш абонемент заморожен, срок действия — до " + m.endDate() + ".";
        }
        if (m.visitsLeft() == null) {
            return "Ваш безлимитный абонемент действует до " + m.endDate() + ".";
        }
        int n = m.visitsLeft();
        return "У вас осталось " + n + " " + plural(n, "визит", "визита", "визитов")
                + " по абонементу, он действует до " + m.endDate() + ".";
    }

    /** Next class of the most attended type, else the next own booking, else the next class in the schedule. */
    private static Optional<String> nextClass(AssistantContext ctx) {
//        Optional<String> favourite = ctx.bookingsByType().stream()
//                .filter(t -> t.attended() > 0)
//                .max(Comparator.comparingInt(TypeStats::attended))
//                .map(TypeStats::type);
//        if (favourite.isPresent()) {
//            Optional<ScheduledClass> next = ctx.schedule().stream()
//                    .filter(c -> favourite.get().equals(c.type())).findFirst();
//            if (next.isPresent()) {
//                return Optional.of("Ближайшее занятие вашего любимого типа «" + favourite.get() + "»: "
//                        + describe(next.get()) + ".");
//            }
//        }
//        if (!ctx.upcomingBookings().isEmpty()) {
//            UpcomingBooking b = ctx.upcomingBookings().getFirst();
//            return Optional.of("Ваше ближайшее занятие: " + b.name() + ", " + AssistantContext.format(b.start()) + ".");
//        }
//        if (!ctx.schedule().isEmpty()) {
//            return Optional.of("Ближайшее занятие в расписании: " + describe(ctx.schedule().getFirst()) + ".");
//        }
        return Optional.empty();
    }

    private static String describe(ScheduledClass c) {
        return c.name() + ", " + AssistantContext.format(c.start()) + ", свободных мест: " + c.freeSpots();
    }

    /** Russian plural form for one, few (2–4) and many. */
    static String plural(int n, String one, String few, String many) {
        int mod100 = Math.abs(n) % 100;
        int mod10 = mod100 % 10;
        if (mod100 >= 11 && mod100 <= 14) {
            return many;
        }
        if (mod10 == 1) {
            return one;
        }
        return mod10 >= 2 && mod10 <= 4 ? few : many;
    }
}
