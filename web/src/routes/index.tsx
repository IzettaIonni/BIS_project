import { useEffect, useState } from "react";
import { createFileRoute, Link } from "@tanstack/react-router";
import { Flame, Trophy } from "lucide-react";
import { Button } from "@/components/ui/button";
import { PageTitle } from "@/components/AppShell";
import { XpCard, BadgeShowcase } from "@/components/Gamification";
import { fmtTime, qrState, useApp } from "@/lib/app-store";
import { pageHead } from "@/lib/head";

export const Route = createFileRoute("/")({
  head: pageHead("Dashboard", "Your gym dashboard: next sessions, XP, streak and badges."),
  component: Dashboard,
});

function Dashboard() {
  const { t, tr, user, bookings, slots, streak } = useApp();
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    const i = setInterval(() => setNow(Date.now()), 15000);
    return () => clearInterval(i);
  }, []);

  const upcoming = bookings
    .filter((b) => b.status === "booked")
    .flatMap((b) => {
      const s = slots.find((x) => x.id === b.slotId);
      if (!s || now >= s.start) return [];
      return [{ b, s, q: qrState(s.start, now) }];
    });

  return (
    <>
      <PageTitle title={`${t("dashboard")}`} sub={`${tr("Welcome back,")} ${user?.name ?? ""}`} />
      <div className="grid gap-4 lg:grid-cols-3">
        <XpCard className="lg:col-span-2" />
        <div className="panel flex flex-col justify-center p-6">
          <Flame className="size-10 text-primary" />
          <div className="mt-2 font-display text-5xl">{streak}</div>
          <div className="text-sm text-muted-foreground">{t("streak")}</div>
        </div>
        <div className="panel p-6 lg:col-span-2">
          <div className="mb-4 flex items-center justify-between">
            <h2 className="text-lg">{t("bookings")}</h2>
            <Button asChild size="sm" variant="secondary" aria-label={t("bookings")}>
              <Link to="/bookings">→</Link>
            </Button>
          </div>
          {upcoming.length === 0 ? (
            <p className="text-sm text-muted-foreground">{tr("No upcoming bookings.")}</p>
          ) : (
            upcoming.map(({ b, s, q }) => (
              <div key={b.id} className="mb-2 flex flex-wrap items-center justify-between gap-3 rounded-lg bg-muted p-4">
                <div>
                  <div className="font-display">{tr(s.title)}</div>
                  <div className="text-xs text-muted-foreground">
                    {fmtTime(s.start)} · {tr(s.hall)}
                  </div>
                </div>
                {q === "open" ? (
                  <Button asChild size="sm">
                    <Link to="/bookings">{t("qrConfirm")}</Link>
                  </Button>
                ) : (
                  <span className="text-xs text-muted-foreground">{t("qrSoon")}</span>
                )}
              </div>
            ))
          )}
        </div>
        <div className="panel flex flex-col gap-3 p-6">
          <Trophy className="size-8 text-primary" />
          <Button asChild>
            <Link to="/schedule">{t("bookSlot")}</Link>
          </Button>
          <Button asChild variant="secondary">
            <Link to="/workouts">{t("startWorkout")}</Link>
          </Button>
        </div>
        <div className="lg:col-span-3">
          <BadgeShowcase />
        </div>
      </div>
    </>
  );
}
