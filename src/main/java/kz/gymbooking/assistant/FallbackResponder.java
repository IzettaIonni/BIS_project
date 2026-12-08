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

/**
 * Rule-based reply from the same context, used when the model is unavailable. Never empty, never throws.
 * Written in the UI language (EN / RU / KZ); Russian is the default.
 */
@Component
public class FallbackResponder {

    static final String UNAVAILABLE =
            "ИИ-ассистент сейчас недоступен, поэтому это краткий автоматический ответ — попробуйте спросить позже.";

    /** The question is not interpreted: the reply is the same short summary for any question. */
    public String reply(AssistantContext ctx, String question) {
        return reply(ctx, question, ReplyLanguage.RU);
    }

    public String reply(AssistantContext ctx, String question, ReplyLanguage lang) {
        ReplyLanguage l = lang == null ? ReplyLanguage.RU : lang;
        if (ctx == null) {
            return unavailable(l);
        }
        try {
            List<String> sentences = new ArrayList<>();
            if (ctx.role() == Role.CLIENT) {
                sentences.add(membership(ctx.membership(), l));
            }
            nextClass(ctx, l).ifPresent(sentences::add);
            if (ctx.visits() != null) {
                sentences.add(visits(ctx.visits().total(), l));
            }
            sentences.add(unavailable(l));
            return String.join(" ", sentences);
        } catch (RuntimeException e) {
            return unavailable(l);
        }
    }

    static String unavailable(ReplyLanguage l) {
        return switch (l) {
            case EN -> "The AI assistant is unavailable right now, so this is a short automatic answer — try asking later.";
            case KZ -> "ЖИ-көмекші қазір қолжетімсіз, сондықтан бұл қысқа автоматты жауап — кейінірек сұрап көріңіз.";
            case RU -> UNAVAILABLE;
        };
    }

    private static String visits(int n, ReplyLanguage l) {
        return switch (l) {
            case EN -> n == 0 ? "You have not been to the gym in the last 30 days."
                    : "In the last 30 days you went to the gym " + n + (n == 1 ? " time." : " times.");
            case KZ -> n == 0 ? "Соңғы 30 күнде сіз залға келмедіңіз."
                    : "Соңғы 30 күнде сіз залға " + n + " рет келдіңіз.";
            case RU -> n == 0 ? "За последние 30 дней вы ещё не были в зале."
                    : "За последние 30 дней вы были в зале " + n + " " + plural(n, "раз", "раза", "раз") + ".";
        };
    }

    private static String membership(MembershipSnapshot m, ReplyLanguage l) {
        if (m == null) {
            return switch (l) {
                case EN -> "You have no active membership right now — you can get one in your profile.";
                case KZ -> "Қазір сізде белсенді абонемент жоқ — оны профильде рәсімдеуге болады.";
                case RU -> "Сейчас у вас нет действующего абонемента — его можно оформить в профиле.";
            };
        }
        if (m.status() == MembershipStatus.FROZEN) {
            return switch (l) {
                case EN -> "Your membership is frozen; it is valid until " + m.endDate() + ".";
                case KZ -> "Абонементіңіз тоқтатылған, ол " + m.endDate() + " дейін жарамды.";
                case RU -> "Ваш абонемент заморожен, срок действия — до " + m.endDate() + ".";
            };
        }
        if (m.visitsLeft() == null) {
            return switch (l) {
                case EN -> "Your unlimited membership is valid until " + m.endDate() + ".";
                case KZ -> "Шексіз абонементіңіз " + m.endDate() + " дейін жарамды.";
                case RU -> "Ваш безлимитный абонемент действует до " + m.endDate() + ".";
            };
        }
        int n = m.visitsLeft();
        return switch (l) {
            case EN -> "You have " + n + (n == 1 ? " visit" : " visits") + " left on your membership; it is valid until "
                    + m.endDate() + ".";
            case KZ -> "Абонементіңізде " + n + " бару қалды, ол " + m.endDate() + " дейін жарамды.";
            case RU -> "У вас осталось " + n + " " + plural(n, "визит", "визита", "визитов")
                    + " по абонементу, он действует до " + m.endDate() + ".";
        };
    }

    /** Next class of the most attended type, else the next own booking, else the next class in the schedule. */
    private static Optional<String> nextClass(AssistantContext ctx, ReplyLanguage l) {
        Optional<String> favourite = ctx.bookingsByType().stream()
                .filter(t -> t.attended() > 0)
                .max(Comparator.comparingInt(TypeStats::attended))
                .map(TypeStats::type);
        if (favourite.isPresent()) {
            Optional<ScheduledClass> next = ctx.schedule().stream()
                    .filter(c -> favourite.get().equals(c.type())).findFirst();
            if (next.isPresent()) {
                String d = describe(next.get(), l);
                return Optional.of(switch (l) {
                    case EN -> "The next class of your favourite type \"" + favourite.get() + "\": " + d + ".";
                    case KZ -> "Сүйікті түріңіздің «" + favourite.get() + "» жақын сабағы: " + d + ".";
                    case RU -> "Ближайшее занятие вашего любимого типа «" + favourite.get() + "»: " + d + ".";
                });
            }
        }
        if (!ctx.upcomingBookings().isEmpty()) {
            UpcomingBooking b = ctx.upcomingBookings().get(0);
            String when = b.name() + ", " + AssistantContext.format(b.start());
            return Optional.of(switch (l) {
                case EN -> "Your next class: " + when + ".";
                case KZ -> "Сіздің жақын сабағыңыз: " + when + ".";
                case RU -> "Ваше ближайшее занятие: " + when + ".";
            });
        }
        if (!ctx.schedule().isEmpty()) {
            String d = describe(ctx.schedule().get(0), l);
            return Optional.of(switch (l) {
                case EN -> "The next class in the schedule: " + d + ".";
                case KZ -> "Кестедегі жақын сабақ: " + d + ".";
                case RU -> "Ближайшее занятие в расписании: " + d + ".";
            });
        }
        return Optional.empty();
    }

    private static String describe(ScheduledClass c, ReplyLanguage l) {
        String spots = switch (l) {
            case EN -> "free spots: ";
            case KZ -> "бос орын: ";
            case RU -> "свободных мест: ";
        };
        return c.name() + ", " + AssistantContext.format(c.start()) + ", " + spots + c.freeSpots();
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
