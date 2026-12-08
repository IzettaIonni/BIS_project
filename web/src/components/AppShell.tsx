import { Link, useNavigate, useRouterState } from "@tanstack/react-router";
import { useEffect, useMemo, useState, type ReactNode } from "react";
import { Bot, CalendarDays, Dumbbell, Flame, LayoutDashboard, LineChart, LogOut, Search, Shield, Ticket, User } from "lucide-react";
import { useApp, type Lang, type TKey } from "@/lib/app-store";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { PLANS } from "@/lib/mock";

const nav: { to: string; k: TKey; icon: typeof User }[] = [
  { to: "/", k: "dashboard", icon: LayoutDashboard },
  { to: "/schedule", k: "schedule", icon: CalendarDays },
  { to: "/bookings", k: "bookings", icon: Ticket },
  { to: "/workouts", k: "workouts", icon: Dumbbell },
  { to: "/analytics", k: "analytics", icon: LineChart },
  { to: "/assistant", k: "assistant", icon: Bot },
  { to: "/profile", k: "profile", icon: User },
];

export function LangSwitch() {
  const { lang, setLang } = useApp();
  return (
    <div className="flex rounded-md border border-border bg-muted p-0.5">
      {(["EN", "RU", "KZ"] as Lang[]).map((l) => (
        <Button
          type="button"
          variant="ghost"
          aria-pressed={lang === l}
          key={l}
          onClick={() => setLang(l)}
          className={cn(
            "rounded px-2.5 py-1 font-display text-xs",
            lang === l ? "bg-gradient-primary text-primary-foreground" : "text-muted-foreground hover:text-foreground",
          )}
        >
          {l}
        </Button>
      ))}
    </div>
  );
}

function GlobalSearch() {
  const { t, tr, slots, exercises } = useApp();
  const [q, setQ] = useState("");
  const res = useMemo(() => {
    const s = q.toLowerCase().trim();
    if (!s) return null;
    return {
      [tr("Schedule slots")]: slots.filter((x) => tr(x.title).toLowerCase().includes(s)).map((x) => ({ label: tr(x.title), to: "/schedule" })),
      [tr("Exercises & muscles")]: exercises
        .filter((x) => (tr(x.name) + tr(x.muscle)).toLowerCase().includes(s))
        .map((x) => ({ label: `${tr(x.name)} · ${tr(x.muscle)}`, to: "/workouts" })),
      [tr("Workout plans")]: PLANS.filter((x) => tr(x.title).toLowerCase().includes(s)).map((x) => ({ label: tr(x.title), to: "/workouts" })),
    };
  }, [q, slots, exercises, tr]);

  return (
    <div className="relative w-full max-w-md">
      <Search className="absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
      <input
        value={q}
        onChange={(e) => setQ(e.target.value)}
        placeholder={t("search")}
        className="h-10 w-full rounded-lg border border-input bg-muted pl-9 pr-3 text-sm outline-none focus:border-primary"
      />
      {res && (
        <div className="absolute z-50 mt-2 w-full rounded-lg border border-border bg-popover p-2 shadow-glow">
          {Object.entries(res).map(([g, items]) => (
            <div key={g} className="mb-1">
              <div className="px-2 py-1 font-display text-[10px] uppercase text-primary">{g}</div>
              {items.length === 0 ? (
                <div className="px-2 py-1 text-xs text-muted-foreground">—</div>
              ) : (
                items.slice(0, 4).map((i) => (
                  <Link key={i.label} to={i.to} onClick={() => setQ("")} className="block rounded px-2 py-1.5 text-sm hover:bg-accent">
                    {i.label}
                  </Link>
                ))
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

export function AppShell({ children }: { children: ReactNode }) {
  const { user, authReady, t, tr, logout, streak, level, lang, activeWorkout } = useApp();
  const navigate = useNavigate();
  const path = useRouterState({ select: (r) => r.location.pathname });
  const [ready, setReady] = useState(false);

  useEffect(() => setReady(true), []);
  useEffect(() => {
    document.documentElement.lang = lang === "KZ" ? "kk" : lang.toLowerCase();
  }, [lang]);
  useEffect(() => {
    if (ready && authReady && !user) navigate({ to: "/login" });
  }, [ready, authReady, user, navigate]);

  if (!user) return null;
  const items = user.role === "Admin" ? [...nav, { to: "/admin", k: "admin" as TKey, icon: Shield }] : nav;

  return (
    <div className="flex min-h-screen">
      <aside className="sticky top-0 hidden h-screen w-60 shrink-0 flex-col bg-gradient-sidebar p-4 text-sidebar-foreground md:flex">
        <div className="mb-8 font-display text-xl">
          Muscles<span className="opacity-70">PRO</span>
        </div>
        <nav className="flex flex-1 flex-col gap-2">
          {items.map((n) => {
            const active = n.to === "/" ? path === "/" : path.startsWith(n.to);
            return (
              <Link
                key={n.to}
                to={n.to}
                className={cn(
                  "flex items-center gap-3 rounded-md border-l-2 px-3 py-2.5 font-display text-xs uppercase transition",
                  active ? "border-sidebar-foreground bg-sidebar-primary shadow-glow" : "border-transparent bg-sidebar-accent/50 hover:bg-sidebar-accent",
                )}
              >
                <n.icon className="size-4 shrink-0" />
                {t(n.k)}
              </Link>
            );
          })}
        </nav>
        <Button
          variant="ghost"
          onClick={() => {
            logout();
            navigate({ to: "/login" });
          }}
          className="flex items-center justify-center gap-2 rounded-md border border-sidebar-border bg-sidebar-accent/40 py-2 text-sm hover:bg-sidebar-accent"
        >
          <LogOut className="size-4" />
          {t("logout")}
        </Button>
      </aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <div className="border-b border-border px-4 py-2 font-display md:hidden">MusclesPRO</div>
        <header className="sticky top-0 z-40 flex items-center gap-2 border-b border-border bg-background/90 px-3 py-3 backdrop-blur sm:gap-4 sm:px-6">
          <div className="flex items-center gap-3">
            <div className="grid size-10 place-items-center rounded-full bg-gradient-primary font-display">{user.name[0]?.toUpperCase()}</div>
            <div className="hidden leading-tight lg:block">
              <div className="text-xs text-muted-foreground">
                {tr("Level")} {level} · {tr(user.role)}
              </div>
              <div className="font-display text-sm">{user.name}</div>
            </div>
          </div>
          <div className="flex flex-1 justify-center">
            <GlobalSearch />
          </div>
          <div className="hidden items-center gap-1 rounded-md bg-muted px-2.5 py-1.5 text-sm sm:flex">
            <Flame className="size-4 text-primary" />
            {streak}
          </div>
          <LangSwitch />
        </header>
        {activeWorkout && path !== "/workouts" && (
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-primary/40 bg-accent/80 px-4 py-2 text-xs sm:px-6">
            <span className="font-display uppercase tracking-wide">
              {tr("In progress")}: {activeWorkout.planTitle ? tr(activeWorkout.planTitle) : tr("Empty workout")}
            </span>
            <Button asChild size="sm">
              <Link to="/workouts">{tr("Workouts")} →</Link>
            </Button>
          </div>
        )}
        <nav className="flex gap-2 overflow-x-auto border-b border-border px-4 py-2 md:hidden">
          {items.map((n) => (
            <Link key={n.to} to={n.to} className="shrink-0 rounded bg-secondary px-3 py-1.5 font-display text-[10px] uppercase">
              {t(n.k)}
            </Link>
          ))}
        </nav>
        <main className="flex-1 p-3 sm:p-6">{children}</main>
      </div>
    </div>
  );
}

export function PageTitle({ title, sub, right }: { title: string; sub?: string; right?: ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
      <div>
        <h1 className="text-2xl md:text-3xl">{title}</h1>
        {sub && <p className="mt-1 text-sm text-muted-foreground">{sub}</p>}
      </div>
      {right}
    </div>
  );
}
