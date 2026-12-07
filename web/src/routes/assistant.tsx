import { useEffect, useState } from "react";
import { createFileRoute } from "@tanstack/react-router";
import { Bot, Send } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { PageTitle } from "@/components/AppShell";
import { useApp, type Lang } from "@/lib/app-store";
import { exName } from "@/lib/mock";
import { translate } from "@/lib/localization";
import { pageHead } from "@/lib/head";
import { cn } from "@/lib/utils";
import { api, ApiError, errorText, type ApiAssistantMessage } from "@/lib/api";

export const Route = createFileRoute("/assistant")({
  head: pageHead("AI Coach", "Ask the AI fitness assistant for plans and progress insights."),
  component: Assistant,
});

const defaultChips = ["Build a 3-day split", "Analyze my weight progress", "Suggest back exercise alternatives"];

function detectPromptLang(text: string, uiLang: Lang): Lang {
  if (/[әіңғүұқөһ]/i.test(text)) return "KZ";
  if (/[а-яё]/i.test(text)) return "RU";
  if (/[a-z]/i.test(text)) return "EN";
  return uiLang;
}

function buildDynamicReply(
  prompt: string,
  lang: Lang,
  ctx: {
    goal: string;
    level: string;
    completedCount: number;
    recentExercises: string[];
    maxWeight: number;
    tr: (s: string) => string;
  },
): string {
  const q = prompt.toLowerCase();
  const goalLabel = ctx.tr(ctx.goal);
  const recentList = ctx.recentExercises.length > 0 ? ctx.recentExercises.join(", ") : "—";

  const isSplit = /split|сплит|жоспар|программ|3-day|3 дня|3 күн/i.test(q);
  const isProgress = /progress|прогресс|нәтиже|weight|вес|салмақ|анализ/i.test(q);
  const isBack = /back|спин|арқа|pull|тяга|тарт/i.test(q);

  if (lang === "RU") {
    if (isSplit) {
      return `План под цель «${goalLabel}» (${ctx.tr(ctx.level)}) на основе ваших ${ctx.completedCount} завершённых тренировок:\n• День 1 (Грудь / Плечи): Жим лёжа 4×8, Жим над головой 3×10, Разведение в стороны 3×15\n• День 2 (Спина / Руки): Становая тяга 4×5, Подтягивания 3×10, Сгибание со штангой 3×12\n• День 3 (Ноги): Приседания 5×5, Жим ногами 3×12\nНедавние упражнения: ${recentList}.`;
    }
    if (isProgress) {
      return `По вашим ${ctx.completedCount} завершённым тренировкам максимальный рабочий вес в логах: ${ctx.maxWeight} кг (цель: «${goalLabel}»). Последние движения: ${recentList}. Добавляйте +2.5 кг при выполнении всех повторений во всех подходах.`;
    }
    if (isBack) {
      return `Для проработки спины под цель «${goalLabel}» попробуйте чередовать базовые и блочные движения (${recentList}): тяга верхнего блока 3×10–12, горизонтальная тяга 3×10–12 и гиперэкстензия 3×12–15 с контролем техники.`;
    }
    return `Отвечаю на ваш запрос («${prompt.trim()}») с учётом цели «${goalLabel}» и ${ctx.completedCount} завершённых тренировок (${recentList}). Держите стабильный отдых 90–150 сек между силовыми подходами и фиксируйте веса после каждой сессии.`;
  }

  if (lang === "KZ") {
    if (isSplit) {
      return `«${goalLabel}» мақсатына (${ctx.tr(ctx.level)}) және ${ctx.completedCount} аяқталған жаттығуға негізделген жоспар:\n• 1-күн (Кеуде / Иық): Стендтік пресс 4×8, Үстеме басу 3×10, Бүйірлік көтеру 3×15\n• 2-күн (Арқа / Қол): Өлі көтеру 4×5, Тартылу 3×10, Штангамен бүгу 3×12\n• 3-күн (Аяқ): Еңкею 5×5, Аяқты басу 3×12\nСоңғы жаттығулар: ${recentList}.`;
    }
    if (isProgress) {
      return `Аяқталған ${ctx.completedCount} жаттығу бойынша ең жоғары салмақ: ${ctx.maxWeight} кг (мақсат: «${goalLabel}»). Соңғы жаттығулар: ${recentList}. Барлық жиынтықта қайталау саны толық орындалғанда салмақты біртіндеп арттырыңыз.`;
    }
    if (isBack) {
      return `«${goalLabel}» мақсаты үшін арқа бұлшықеттеріне (${recentList}): жоғарғы блокты тарту 3×10–12, отырып тарту 3×10–12 және гиперэкстензия 3×12–15 орындап көріңіз.`;
    }
    return `«${prompt.trim()}» сұрағыңызға «${goalLabel}» мақсаты мен ${ctx.completedCount} аяқталған жаттығуды (${recentList}) ескере отырып жауап беремін. Күш жаттығулары арасында 90–150 сек үзіліс жасаңыз.`;
  }

  if (isSplit) {
    return `Split tailored for "${goalLabel}" (${ctx.tr(ctx.level)}) across ${ctx.completedCount} completed workouts:\n• Day 1 (Chest / Shoulders): Bench Press 4×8, Overhead Press 3×10, Lateral Raise 3×15\n• Day 2 (Back / Arms): Deadlift 4×5, Pull-up 3×10, Barbell Curl 3×12\n• Day 3 (Legs): Squat 5×5, Leg Press 3×12\nRecent movements: ${recentList}.`;
  }
  if (isProgress) {
    return `Across ${ctx.completedCount} completed workouts, your peak logged weight is ${ctx.maxWeight} kg (goal: "${goalLabel}"). Recent exercises: ${recentList}. Progress weight once top reps are hit cleanly across all sets.`;
  }
  if (isBack) {
    return `For back development aligned with "${goalLabel}" (recent: ${recentList}), combine vertical pulls, horizontal rows, and posterior chain work while keeping controlled tempo.`;
  }
  return `Regarding "${prompt.trim()}" for your "${goalLabel}" goal and ${ctx.completedCount} completed workouts (${recentList}): keep rest intervals consistent and track every working set.`;
}

function Assistant() {
  const { t, tr, lang, completedWorkouts, userProfile, exercises } = useApp();
  const [msgs, setMsgs] = useState<{ me: boolean; text: string; source?: "LLM" | "FALLBACK" }[]>([]);
  const [chips, setChips] = useState<string[]>(defaultChips);
  const [q, setQ] = useState("");
  const [loading, setLoading] = useState(false);

  const offlineReply = (trimmed: string): string => {

    const targetLang = detectPromptLang(trimmed, lang);
    const recentIds = Array.from(
      new Set(completedWorkouts.flatMap((w) => w.rows.map((r) => r.exId))),
    ).slice(0, 4);
    const recentNames = recentIds.map((id) => translate(exName(id, exercises), targetLang));
    const maxWeight = completedWorkouts.reduce(
      (maxW, w) => Math.max(maxW, ...w.rows.map((r) => r.weight)),
      0,
    );

    const reply = buildDynamicReply(trimmed, targetLang, {
      goal: userProfile?.goal ?? "Muscle Gain",
      level: userProfile?.level ?? "Intermediate",
      completedCount: completedWorkouts.length,
      recentExercises: recentNames,
      maxWeight,
      tr: (s) => translate(s, targetLang),
    });

    return reply;
  };
  // History from the backend (newest first in the API, shown oldest first).
  useEffect(() => {
    api<ApiAssistantMessage[]>("/assistant/messages?limit=20")
      .then((list) =>
        setMsgs(list.slice().reverse().map((m) => ({ me: m.role === "USER", text: m.text, source: m.source }))),
      )
      .catch(() => undefined);
  }, []);
  // Suggested questions follow the UI language.
  useEffect(() => {
    api<string[]>(`/assistant/suggestions?lang=${lang}`)
      .then((s) => s.length > 0 && setChips(s.slice(0, 4)))
      .catch(() => undefined);
  }, [lang]);

  const send = async (text: string) => {
    const trimmed = text.trim();
    if (!trimmed || loading) return;
    setMsgs((m) => [...m, { me: true, text: trimmed }]);
    setQ("");
    setLoading(true);
    try {
      const res = await api<{ reply: ApiAssistantMessage; source: "LLM" | "FALLBACK" }>("/assistant/messages", {
        method: "POST",
        json: { text: trimmed.slice(0, 1000), lang },
      });
      setMsgs((m) => [...m, { me: false, text: res.reply.text, source: res.source }]);
    } catch (e) {
      if (e instanceof ApiError && e.code === "RATE_LIMITED") {
        toast.error(tr("Too many questions, try again later"));
      } else {
        // Backend unreachable: answer locally from workout logs so the page still works offline.
        toast.error(errorText(e));
        setMsgs((m) => [...m, { me: false, text: offlineReply(trimmed) }]);
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <>
      <PageTitle title={t("assistant")} sub={tr("Demo responses — connect AI later for real answers.")} />
      <div className="panel flex h-[65vh] flex-col p-5">
        <div className="flex-1 space-y-3 overflow-y-auto">
          {msgs.length === 0 && (
            <div className="grid h-full place-items-center text-center text-muted-foreground">
              <div>
                <Bot className="mx-auto mb-2 size-12 text-primary" />
                {tr("Ask me anything about your training.")}
              </div>
            </div>
          )}
          {msgs.map((m, i) => (
            <div
              key={i}
              className={cn(
                "max-w-xl whitespace-pre-line rounded-xl p-4 text-sm",
                m.me ? "ml-auto bg-gradient-primary" : "border border-border bg-muted",
              )}
            >
              {m.text}
              {!m.me && m.source && (
                <div className="mt-2 text-[10px] uppercase tracking-wide text-muted-foreground">
                  {m.source === "LLM" ? tr("Answered by Claude") : tr("Quick answer (AI offline)")}
                </div>
              )}
              {!m.me && (
                <div className="mt-3">
                  <Button
                    size="sm"
                    variant="secondary"
                    onClick={() => {
                      navigator.clipboard?.writeText(m.text);
                      toast.success(tr("Copied — apply to plan"));
                    }}
                  >
                    {tr("Copy / Apply to plan")}
                  </Button>
                </div>
              )}
            </div>
          ))}
          {loading && <div className="w-24 animate-pulse rounded-xl bg-muted p-4 text-sm">…</div>}
        </div>
        <div className="mt-4 flex flex-wrap gap-2">
          {chips.map((c) => (
            <Button key={c} size="sm" variant="chip" onClick={() => send(tr(c))}>
              {tr(c)}
            </Button>
          ))}
        </div>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            send(q);
          }}
          className="mt-3 flex gap-2"
        >
          <Input value={q} onChange={(e) => setQ(e.target.value)} placeholder={tr("Type a message…")} />
          <Button type="submit">
            <Send />
            {tr("Send")}
          </Button>
        </form>
      </div>
    </>
  );
}
