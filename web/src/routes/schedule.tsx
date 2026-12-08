import { useEffect, useState } from "react";
import { createFileRoute } from "@tanstack/react-router";
import { toast } from "sonner";
import { PageTitle } from "@/components/AppShell";
import { Button } from "@/components/ui/button";
import { canBook, fmtTime, useApp } from "@/lib/app-store";
import { pageHead } from "@/lib/head";

export const Route = createFileRoute("/schedule")({
  head: pageHead("Schedule", "Upcoming classes from the gym schedule."),
  component: Schedule,
});

function Schedule() {
  const { t, tr, slots, bookings, book } = useApp();
  // Re-render every 30 s so a class disappears from the list once it starts.
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const i = setInterval(() => setNow(Date.now()), 30_000);
    return () => clearInterval(i);
  }, []);
  const upcoming = slots.filter((s) => s.start > now).sort((a, b) => a.start - b.start);

  return (
    <>
      <PageTitle title={t("schedule")} sub={tr("Next 7 days")} />
      {upcoming.length === 0 && <p className="text-sm text-muted-foreground">{tr("No classes yet")}</p>}
      <div className="grid gap-3 md:grid-cols-2">
        {upcoming.map((s) => {
          const left = Math.max(0, s.capacity - s.booked);
          const mine = bookings.some((b) => b.slotId === s.id && (b.status === "booked" || b.status === "confirmed"));
          return (
            <div key={s.id} className="rounded-xl border border-border bg-card p-4">
              <div className="font-display text-lg uppercase">{s.title}</div>
              <div className="text-sm text-muted-foreground">
                {new Date(s.start).toLocaleDateString()} {fmtTime(s.start)} · {s.durMin} min · {s.hall} · {s.type}
              </div>
              <div className="mt-3 flex items-center justify-between">
                <span className="text-xs text-muted-foreground">
                  {left} {t("spotsLeft")}
                </span>
                {mine ? (
                  <span className="text-xs text-success">{t("booked")}</span>
                ) : (
                  <Button
                    size="sm"
                    disabled={!canBook(s, bookings, slots, now)}
                    onClick={async () => {
                      if (await book(s.id)) toast.success(t("booked"));
                    }}
                  >
                    {t("bookSlot")}
                  </Button>
                )}
              </div>
            </div>
          );
        })}
      </div>
    </>
  );
}
