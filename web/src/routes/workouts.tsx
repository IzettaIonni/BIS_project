import { useEffect, useState } from "react";
import { createFileRoute, useBlocker } from "@tanstack/react-router";
import { ArrowDown, ArrowUp, Check, Lock, Plus, Trash2 } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { PageTitle } from "@/components/AppShell";
import { useApp, type CompletedWorkoutSession, type WorkoutRow } from "@/lib/app-store";
import { MUSCLES, exName, type Plan } from "@/lib/mock";
import { pageHead } from "@/lib/head";
import { cn } from "@/lib/utils";

export const Route = createFileRoute("/workouts")({
  head: pageHead("Workouts", "Build workout plans and run live workouts with a timer."),
  component: Workouts,
});

const move = <T,>(a: T[], i: number, d: number) => {
  const j = i + d;
  if (j < 0 || j >= a.length) return a;
  const c = [...a];
  const first = c[i];
  const second = c[j];
  if (first === undefined || second === undefined) return a;
  [c[i], c[j]] = [second, first];
  return c;
};

const fmt = (s: number) =>
  [Math.floor(s / 3600), Math.floor(s / 60) % 60, s % 60]
    .map((n) => String(n).padStart(2, "0"))
    .join(":");

function ItemsEditor({
  items,
  onChange,
  locked,
  actual,
}: {
  items: WorkoutRow[];
  onChange: (r: WorkoutRow[]) => void;
  locked: boolean;
  actual?: boolean;
}) {
  const { tr, exercises } = useApp();
  const set = (i: number, p: Partial<WorkoutRow>) =>
    onChange(
      items.map((x, k) =>
        k === i
          ? {
              ...x,
              ...p,
              done:
                p.sets !== undefined
                  ? Array.from({ length: p.sets }, (_, n) => x.done[n] ?? false)
                  : (p.done ?? x.done),
            }
          : x,
      ),
    );

  return (
    <div className="space-y-2">
      {items.map((it, i) => (
        <div key={i} className={cn("flex flex-wrap items-center gap-3 rounded-lg bg-muted p-3", locked && "opacity-80")}>
          {locked ? (
            <Lock className="size-4 text-muted-foreground" />
          ) : (
            <div className="flex flex-col">
              <Button
                size="icon"
                variant="ghost"
                title={tr("Move up")}
                aria-label={tr("Move up")}
                onClick={() => onChange(move(items, i, -1))}
                className="text-muted-foreground hover:text-primary"
              >
                <ArrowUp className="size-4" />
              </Button>
              <Button
                size="icon"
                variant="ghost"
                title={tr("Move down")}
                aria-label={tr("Move down")}
                onClick={() => onChange(move(items, i, 1))}
                className="text-muted-foreground hover:text-primary"
              >
                <ArrowDown className="size-4" />
              </Button>
            </div>
          )}
          <div className="min-w-40 flex-1 break-words font-semibold">{tr(exName(it.exId, exercises))}</div>
          {(["sets", "reps", "weight"] as const).map((f) => (
            <label key={f} className="flex items-center gap-1 text-xs text-muted-foreground">
              {tr(f === "weight" ? "kg" : f)}
              <Input
                type="number"
                disabled={locked}
                value={it[f]}
                onChange={(e) => set(i, { [f]: Math.max(0, +e.target.value) })}
                className="h-8 w-16"
              />
            </label>
          ))}
          {actual && (
            <div className="flex gap-1">
              {it.done.map((d, n) => (
                <Button
                  size="icon"
                  variant="ghost"
                  aria-label={`${tr("Set")} ${n + 1}`}
                  aria-pressed={d}
                  key={n}
                  disabled={locked}
                  onClick={() => set(i, { done: it.done.map((x, k) => (k === n ? !x : x)) })}
                  className={cn(
                    "grid size-7 place-items-center rounded border text-xs",
                    d ? "border-success bg-success text-background" : "border-border",
                  )}
                >
                  {d ? <Check className="size-3" /> : n + 1}
                </Button>
              ))}
            </div>
          )}
          {!locked && (
            <Button
              size="icon"
              variant="ghost"
              aria-label={tr("Delete")}
              title={tr("Delete")}
              onClick={() => onChange(items.filter((_, k) => k !== i))}
              className="text-muted-foreground hover:text-destructive"
            >
              <Trash2 className="size-4" />
            </Button>
          )}
        </div>
      ))}
    </div>
  );
}

function Picker({ onPick }: { onPick: (id: string) => void }) {
  const { tr, exercises } = useApp();
  const [m, setM] = useState<string>("Chest");
  return (
    <div className="rounded-lg border border-dashed border-border p-3">
      <div className="mb-2 flex flex-wrap gap-2">
        {MUSCLES.map((x) => (
          <Button key={x} size="sm" variant="chip" data-active={m === x} onClick={() => setM(x)}>
            {tr(x)}
          </Button>
        ))}
      </div>
      <div className="flex flex-wrap gap-2">
        {exercises
          .filter((e) => e.muscle === m)
          .map((e) => (
            <Button key={e.id} size="sm" variant="secondary" onClick={() => onPick(e.id)}>
              <Plus />
              {tr(e.name)}
            </Button>
          ))}
      </div>
    </div>
  );
}

function Workouts() {
  const {
    t,
    tr,
    plans,
    setPlans,
    activeWorkout,
    startWorkout,
    updateActiveWorkout,
    tickActiveWorkout,
    finishWorkout,
    completedWorkouts,
    updateWorkoutComment,
    exercises,
  } = useApp();

  const [draft, setDraft] = useState<{ title: string; items: WorkoutRow[] } | null>(null);
  const [confirmFinish, setConfirmFinish] = useState(false);
  const [viewingCompleted, setViewingCompleted] = useState<CompletedWorkoutSession | null>(null);
  const [commentDraft, setCommentDraft] = useState("");

  const isRunning = activeWorkout?.status === "in_progress";

  useEffect(() => {
    if (!isRunning) return;
    const i = setInterval(() => tickActiveWorkout(), 1000);
    return () => clearInterval(i);
  }, [isRunning, tickActiveWorkout]);

  useEffect(() => {
    if (!isRunning) return;
    const onBeforeUnload = (e: BeforeUnloadEvent) => {
      e.preventDefault();
      e.returnValue = "";
    };
    window.addEventListener("beforeunload", onBeforeUnload);
    return () => window.removeEventListener("beforeunload", onBeforeUnload);
  }, [isRunning]);

  const blocker = useBlocker({
    shouldBlockFn: () => Boolean(isRunning),
    enableBeforeUnload: false,
    withResolver: true,
  });

  const handleFinishConfirmed = () => {
    const saved = finishWorkout(commentDraft);
    setConfirmFinish(false);
    if (saved) {
      setViewingCompleted(saved);
      setCommentDraft(saved.comment);
      toast.success(`+100 ${tr("XP")}`);
    }
  };

  const activeCompleted =
    viewingCompleted
      ? completedWorkouts.find((w) => w.id === viewingCompleted.id) ?? viewingCompleted
      : null;

  const locked = Boolean(activeCompleted?.isFrozen);

  return (
    <>
      <PageTitle
        title={t("workouts")}
        sub={tr("Plans are templates. Active workouts are logged live.")}
        right={
          !activeWorkout &&
          !activeCompleted && (
            <Button onClick={() => setDraft({ title: "", items: [] })}>
              <Plus />
              {tr("Create plan")}
            </Button>
          )
        }
      />

      {activeWorkout ? (
        <>
          <div className="sticky top-16 z-30 mb-4 flex flex-wrap items-center gap-4 rounded-xl border border-primary bg-card p-4 shadow-glow">
            <div className="font-display text-4xl tabular-nums">{fmt(activeWorkout.sec)}</div>
            <span className="rounded-full bg-accent px-3 py-1 font-display text-[10px] uppercase">{tr("In progress")}</span>
            <div className="ml-auto flex gap-2">
              <Button size="lg" onClick={() => setConfirmFinish(true)}>
                {t("finishWorkout")}
              </Button>
            </div>
          </div>

          <div className="panel space-y-4 p-5">
            <ItemsEditor
              items={activeWorkout.rows}
              onChange={(rows) => updateActiveWorkout({ rows })}
              locked={false}
              actual
            />
            <Picker
              onPick={(id) =>
                updateActiveWorkout({
                  rows: [...activeWorkout.rows, { exId: id, sets: 3, reps: 10, weight: 20, done: [false, false, false] }],
                })
              }
            />
          </div>
        </>
      ) : activeCompleted ? (
        <>
          <div className="sticky top-16 z-30 mb-4 flex flex-wrap items-center gap-4 rounded-xl border border-primary bg-card p-4 shadow-glow">
            <div className="font-display text-4xl tabular-nums text-muted-foreground">{fmt(activeCompleted.durationSec)}</div>
            <span className="rounded-full bg-success px-3 py-1 font-display text-[10px] uppercase text-background">
              {tr("Completed")}
            </span>
            <div className="ml-auto flex gap-2">
              <Button
                variant="secondary"
                onClick={() => {
                  setViewingCompleted(null);
                  setCommentDraft("");
                }}
              >
                {tr("Close")}
              </Button>
            </div>
          </div>

          <div className="panel space-y-4 p-5">
            <div className="flex items-center gap-2 text-sm text-muted-foreground">
              <Lock className="size-4" />
              {tr("Exercise list is frozen after completion.")}
            </div>
            <ItemsEditor items={activeCompleted.rows} onChange={() => {}} locked={locked} actual />
            <div className="space-y-2 border-t border-border pt-4">
              <h3 className="text-sm">{tr("Workout comment")}</h3>
              <Textarea
                value={commentDraft}
                onChange={(e) => setCommentDraft(e.target.value)}
                placeholder={tr("Felt strong on bench press, increase weight next week")}
              />
              <Button
                onClick={() => {
                  updateWorkoutComment(activeCompleted.id, commentDraft);
                  toast.success(tr("Comment saved"));
                }}
              >
                {t("saveComment")}
              </Button>
            </div>
          </div>
        </>
      ) : draft ? (
        <div className="panel space-y-4 p-5">
          <Input
            placeholder={tr("Push Day — Chest & Shoulders")}
            value={draft.title}
            onChange={(e) => setDraft({ ...draft, title: e.target.value })}
            className="font-display text-lg"
          />
          <ItemsEditor items={draft.items} onChange={(items) => setDraft({ ...draft, items })} locked={false} />
          <Picker
            onPick={(id) =>
              setDraft({ ...draft, items: [...draft.items, { exId: id, sets: 3, reps: 10, weight: 20, done: [] }] })
            }
          />
          <div className="flex gap-2">
            <Button
              disabled={!draft.title || !draft.items.length}
              onClick={() => {
                setPlans([
                  ...plans,
                  { id: crypto.randomUUID(), title: draft.title, items: draft.items.map(({ done: _d, ...r }) => r) },
                ]);
                setDraft(null);
                toast.success(tr("Plan saved"));
              }}
            >
              {tr("Save plan")}
            </Button>
            <Button variant="secondary" onClick={() => setDraft(null)}>
              {tr("Cancel")}
            </Button>
          </div>
        </div>
      ) : (
        <div className="space-y-6">
          <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
            {plans.map((p) => (
              <div key={p.id} className="panel flex flex-col p-5">
                <h3 className="text-lg">{tr(p.title)}</h3>
                <ul className="my-3 flex-1 space-y-1 text-sm text-muted-foreground">
                  {p.items.map((i, k) => (
                    <li key={k}>
                      {tr(exName(i.exId, exercises))} — {i.sets}×{i.reps} @ {i.weight} {tr("kg")}
                    </li>
                  ))}
                </ul>
                <Button onClick={() => startWorkout(p)}>{t("startWorkout")}</Button>
              </div>
            ))}
            <Button
              variant="ghost"
              onClick={() => startWorkout()}
              className="panel grid min-h-40 place-items-center border-dashed font-display text-sm uppercase text-muted-foreground hover:text-primary"
            >
              <Plus />
              {tr("Empty workout")}
            </Button>
          </div>

          {completedWorkouts.length > 0 && (
            <div className="panel space-y-3 p-5">
              <h2 className="text-lg">{tr("Completed")}</h2>
              <div className="space-y-2">
                {completedWorkouts.map((w) => (
                  <div key={w.id} className="flex flex-wrap items-center justify-between gap-3 rounded-lg bg-muted p-3">
                    <div>
                      <div className="font-semibold">{w.planTitle ? tr(w.planTitle) : tr("Empty workout")}</div>
                      <div className="text-xs text-muted-foreground">
                        {new Date(w.finishedAt).toLocaleDateString()} · {fmt(w.durationSec)}
                      </div>
                      {w.comment && <div className="mt-1 text-xs">{w.comment}</div>}
                    </div>
                    <Button
                      size="sm"
                      variant="secondary"
                      onClick={() => {
                        setViewingCompleted(w);
                        setCommentDraft(w.comment);
                      }}
                    >
                      {tr("Workout comment")}
                    </Button>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      )}

      <AlertDialog open={confirmFinish} onOpenChange={setConfirmFinish}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{tr("Finish workout?")}</AlertDialogTitle>
            <AlertDialogDescription>
              {tr("The timer stops and exercises become read-only. You can still edit the comment.")}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>{tr("Cancel")}</AlertDialogCancel>
            <AlertDialogAction onClick={handleFinishConfirmed}>{t("finishWorkout")}</AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      <AlertDialog open={blocker.status === "blocked"}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{tr("In progress")}</AlertDialogTitle>
            <AlertDialogDescription>{tr("Active workouts are logged live.")}</AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel onClick={() => blocker.reset?.()}>{tr("Cancel")}</AlertDialogCancel>
            <AlertDialogAction onClick={() => blocker.proceed?.()}>{tr("Close")}</AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}
