import { useEffect, useMemo, useState } from "react";
import { createFileRoute } from "@tanstack/react-router";
import { CartesianGrid, Cell, Line, LineChart, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { Button } from "@/components/ui/button";
import { PageTitle } from "@/components/AppShell";
import { useApp } from "@/lib/app-store";
import { MUSCLES, exMuscle } from "@/lib/mock";
import { pageHead } from "@/lib/head";
import { api, type ApiMetric } from "@/lib/api";

export const Route = createFileRoute("/analytics")({
  head: pageHead("Analytics", "Muscle distribution and performance progress charts."),
  component: Analytics,
});

const ranges = { "7 Days": 7, "30 Days": 30, "All Time": null } as const;
const colors = ["var(--chart-1)", "var(--chart-2)", "var(--chart-3)", "var(--chart-4)", "var(--chart-5)"];
const tooltipStyle = { background: "var(--color-popover)", border: "1px solid var(--color-border)", borderRadius: 8 };

function Analytics() {
  const { t, tr, completedWorkouts, exercises } = useApp();
  const [r, setR] = useState<keyof typeof ranges>("30 Days");
  const [metric, setMetric] = useState<"weight" | "reps" | "sets">("weight");
  const [picked, setPicked] = useState<string | null>(null);

  const filteredWorkouts = useMemo(() => {
    const days = ranges[r];
    if (days === null) return [...completedWorkouts].sort((a, b) => a.finishedAt - b.finishedAt);
    const cutoff = Date.now() - days * 86_400_000;
    return completedWorkouts
      .filter((w) => w.finishedAt >= cutoff)
      .sort((a, b) => a.finishedAt - b.finishedAt);
  }, [completedWorkouts, r]);

  const pie = useMemo(() => {
    const counts = new Map<string, number>();
    for (const m of MUSCLES) counts.set(m, 0);
    for (const w of filteredWorkouts) {
      for (const row of w.rows) {
        const m = exMuscle(row.exId, exercises);
        if (!m) continue;
        const doneCount = row.done.filter(Boolean).length;
        const activeSets = doneCount > 0 ? doneCount : row.sets;
        counts.set(m, (counts.get(m) ?? 0) + Math.max(1, activeSets));
      }
    }
    return MUSCLES.map((m) => ({ name: tr(m), value: counts.get(m) ?? 0 }));
  }, [filteredWorkouts, exercises, tr]);

  const total = pie.reduce((a, b) => a + b.value, 0);

  // Until the user picks one, show the exercise done most often in the period, so the chart is not empty.
  const ex = useMemo(() => {
    if (picked) return picked;
    const uses = new Map<string, number>();
    for (const w of filteredWorkouts) for (const row of w.rows) uses.set(row.exId, (uses.get(row.exId) ?? 0) + 1);
    const top = [...uses.entries()].sort((a, b) => b[1] - a[1])[0]?.[0];
    return top ?? exercises[0]?.id ?? "e1";
  }, [picked, filteredWorkouts, exercises]);

  const line = useMemo(() => {
    const pts: { date: string; value: number }[] = [];
    for (const w of filteredWorkouts) {
      const matching = w.rows.filter((row) => row.exId === ex);
      if (matching.length === 0) continue;
      let val = 0;
      if (metric === "weight") {
        val = Math.max(...matching.map((row) => row.weight));
      } else if (metric === "reps") {
        val = Math.max(...matching.map((row) => row.reps));
      } else {
        val = matching.reduce((sum, row) => {
          const doneCount = row.done.filter(Boolean).length;
          return sum + (doneCount > 0 ? doneCount : row.sets);
        }, 0);
      }
      const d = new Date(w.finishedAt);
      pts.push({ date: `${d.getDate()}.${d.getMonth() + 1}`, value: +val.toFixed(1) });
    }
    return pts;
  }, [filteredWorkouts, ex, metric]);

  return (
    <>
      <PageTitle
        title={t("analytics")}
        sub={tr("Only completed workouts count.")}
        right={
          <div className="flex flex-wrap gap-2">
            {(Object.keys(ranges) as (keyof typeof ranges)[]).map((k) => (
              <Button key={k} size="sm" variant="chip" data-active={r === k} onClick={() => setR(k)}>
                {tr(k)}
              </Button>
            ))}
          </div>
        }
      />
      <DeviceHeartRate />
      <div className="grid gap-4 lg:grid-cols-5">
        <div className="panel p-5 lg:col-span-2">
          <h2 className="mb-2 text-lg">{tr("Muscle distribution")}</h2>
          <div className="h-64">
            <ResponsiveContainer>
              <PieChart>
                <Pie nameKey="name" data={pie} dataKey="value" innerRadius={55} outerRadius={95} paddingAngle={3} stroke="none">
                  {pie.map((_, i) => (
                    <Cell key={i} fill={colors[i % colors.length]} />
                  ))}
                </Pie>
                <Tooltip contentStyle={tooltipStyle} itemStyle={{ color: "var(--color-foreground)" }} />
              </PieChart>
            </ResponsiveContainer>
          </div>
          <div className="grid grid-cols-2 gap-2 text-sm">
            {pie.map((p, i) => (
              <div key={p.name} className="flex items-center gap-2">
                <span className="size-3 rounded-sm" style={{ background: colors[i % colors.length] }} />
                {p.name}
                <span className="ml-auto text-muted-foreground">{total > 0 ? `${Math.round((p.value / total) * 100)}%` : "0%"}</span>
              </div>
            ))}
          </div>
        </div>
        <div className="panel p-5 lg:col-span-3">
          <div className="mb-4 flex flex-wrap items-center gap-2">
            <h2 className="mr-auto text-lg">{tr("Performance")}</h2>
            {(["weight", "reps", "sets"] as const).map((m) => (
              <Button key={m} size="sm" variant="chip" data-active={metric === m} onClick={() => setMetric(m)}>
                {tr(m === "weight" ? "Weight (kg)" : m)}
              </Button>
            ))}
            <select
              value={ex}
              aria-label={tr("Exercise")}
              onChange={(e) => setPicked(e.target.value)}
              className="h-8 rounded-md border border-input bg-muted px-2 text-sm"
            >
              {exercises.map((e) => (
                <option key={e.id} value={e.id}>
                  {tr(e.name)}
                </option>
              ))}
            </select>
          </div>
          <div className="h-72">
            {line.length === 0 ? (
              <div className="flex h-full items-center justify-center text-center text-sm text-muted-foreground">
                {tr("No completed workouts with this exercise in the selected period.")}
              </div>
            ) : (
              <ResponsiveContainer>
                <LineChart data={line}>
                  <CartesianGrid stroke="var(--color-border)" strokeDasharray="3 3" />
                  <XAxis dataKey="date" stroke="var(--color-muted-foreground)" fontSize={12} />
                  <YAxis stroke="var(--color-muted-foreground)" fontSize={12} />
                  <Tooltip contentStyle={tooltipStyle} itemStyle={{ color: "var(--color-foreground)" }} />
                  <Line
                    name={tr(metric === "weight" ? "Weight (kg)" : metric)}
                    type="monotone"
                    dataKey="value"
                    stroke="var(--color-primary)"
                    strokeWidth={3}
                    dot={{ r: 4, fill: "var(--color-primary)" }}
                    activeDot={{ r: 6 }}
                  />
                </LineChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>
      </div>
    </>
  );
}

function DeviceHeartRate() {
  const { tr } = useApp();
  const [points, setPoints] = useState<{ day: string; bpm: number }[] | null>(null);

  useEffect(() => {
    const to = new Date();
    const from = new Date(to.getTime() - 7 * 86_400_000);
    const q = `type=HEART_RATE&from=${encodeURIComponent(from.toISOString())}&to=${encodeURIComponent(to.toISOString())}`;
    api<ApiMetric[]>(`/users/me/metrics?${q}`)
      .then((list) => {
        const byDay = new Map<string, number[]>();
        for (const m of list) {
          const day = new Date(m.recordedAt).toLocaleDateString(undefined, { day: "2-digit", month: "2-digit" });
          byDay.set(day, [...(byDay.get(day) ?? []), m.value]);
        }
        setPoints(
          [...byDay.entries()].map(([day, v]) => ({ day, bpm: Math.round(v.reduce((a, b) => a + b, 0) / v.length) })),
        );
      })
      .catch(() => setPoints([]));
  }, []);

  return (
    <div className="panel mb-4 p-5">
      <div className="mb-1 font-display uppercase">{tr("Heart rate from your device")}</div>
      <div className="mb-3 text-xs text-muted-foreground">{tr("Average per day, bpm")}</div>
      {points === null ? (
        <div className="h-48 animate-pulse rounded-lg bg-muted" />
      ) : points.length === 0 ? (
        <div className="text-sm text-muted-foreground">{tr("No device data yet")}</div>
      ) : (
        <div className="h-48">
          <ResponsiveContainer width="100%" height="100%">
            <LineChart data={points}>
              <CartesianGrid strokeDasharray="3 3" stroke="var(--color-border)" />
              <XAxis dataKey="day" stroke="var(--color-muted-foreground)" fontSize={12} />
              <YAxis stroke="var(--color-muted-foreground)" fontSize={12} domain={["dataMin - 5", "dataMax + 5"]} />
              <Tooltip contentStyle={tooltipStyle} itemStyle={{ color: "var(--color-foreground)" }} />
              <Line type="monotone" dataKey="bpm" stroke="var(--color-primary)" strokeWidth={2} dot={false} />
            </LineChart>
          </ResponsiveContainer>
        </div>
      )}
    </div>
  );
}
