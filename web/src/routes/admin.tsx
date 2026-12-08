import { useCallback, useEffect, useState } from "react";
import { createFileRoute } from "@tanstack/react-router";
import { Ban, Pencil, Plus, ScanLine, UserCog, Users } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { PageTitle } from "@/components/AppShell";
import { fmtTime, useApp } from "@/lib/app-store";
import {
  api,
  ApiError,
  errorText,
  type ApiBooking,
  type ApiCheckIn,
  type ApiClass,
  type ApiExercise,
  type ApiMuscleGroup,
  type ApiRole,
  type ApiTrainer,
  type ApiUser,
  type ApiVisit,
  type Page,
} from "@/lib/api";
import { pageHead } from "@/lib/head";
import { locales } from "@/lib/localization";
import { cn } from "@/lib/utils";

export const Route = createFileRoute("/admin")({
  head: pageHead("Admin panel", "Schedule, QR check-in at reception, users and the exercise catalog."),
  component: Admin,
});

type Tab = "Scanner" | "Schedule" | "Users" | "Exercises";

/** Every action here goes straight to the backend; what a role may do is decided by the API. */
function Admin() {
  const { t, tr, apiRole } = useApp();
  const isAdmin = apiRole === "ADMIN";
  const tabs: Tab[] = isAdmin ? ["Scanner", "Schedule", "Users", "Exercises"] : ["Scanner", "Schedule", "Exercises"];
  const [tab, setTab] = useState<Tab>("Scanner");
  const [users, setUsers] = useState<ApiUser[]>([]);

  const loadUsers = useCallback(() => {
    if (!isAdmin) return;
    api<Page<ApiUser>>("/users?limit=100")
      .then((p) => setUsers(p.items))
      .catch((e) => toast.error(errorText(e)));
  }, [isAdmin]);
  useEffect(loadUsers, [loadUsers]);

  if (apiRole !== "ADMIN" && apiRole !== "STAFF") {
    return <p className="text-muted-foreground">{tr("Access denied.")}</p>;
  }
  const nameOf = (id: number) => users.find((u) => u.id === id)?.fullName ?? `#${id}`;

  return (
    <>
      <PageTitle title={t("admin")} />
      <div className="mb-4 flex flex-wrap gap-2">
        {tabs.map((k) => (
          <Button key={k} variant="chip" size="sm" data-active={tab === k} onClick={() => setTab(k)}>
            {tr(k)}
          </Button>
        ))}
      </div>
      {tab === "Scanner" && <Scanner nameOf={nameOf} />}
      {tab === "Schedule" && <Schedule canEdit={isAdmin} nameOf={nameOf} />}
      {tab === "Users" && isAdmin && <UsersTab users={users} reload={loadUsers} />}
      {tab === "Exercises" && <Exercises canEdit={isAdmin} />}
    </>
  );
}

const denyText: Record<string, string> = {
  TOKEN_INVALID: "Not a valid entry code.",
  TOKEN_EXPIRED: "The code has expired (it lives 5 minutes). Ask for a new one.",
  TOKEN_ALREADY_USED: "This code was already used.",
  NO_ACTIVE_MEMBERSHIP: "No active membership.",
  NO_VISITS_LEFT: "No visits left on the membership.",
};

function Scanner({ nameOf }: { nameOf: (id: number) => string }) {
  const { tr, lang } = useApp();
  const [code, setCode] = useState("");
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<ApiCheckIn | null>(null);
  const [visits, setVisits] = useState<ApiVisit[]>([]);

  const loadVisits = useCallback(() => {
    api<Page<ApiVisit>>("/access/visits?limit=10")
      .then((p) => setVisits(p.items))
      .catch(() => setVisits([]));
  }, []);
  useEffect(loadVisits, [loadVisits]);

  const check = async () => {
    const token = code.trim();
    if (!token) return;
    setBusy(true);
    try {
      const r = await api<ApiCheckIn>("/access/check-in", { method: "POST", json: { token, gate: "reception" } });
      setResult(r);
      setCode("");
      loadVisits();
    } catch (e) {
      toast.error(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const granted = result?.decision === "GRANTED";
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <div className="panel space-y-3 p-5">
        <h2 className="flex items-center gap-2 text-lg">
          <ScanLine className="text-primary" />
          {tr("QR check-in")}
        </h2>
        <p className="text-sm text-muted-foreground">{tr("Paste the code the member copied from the QR screen.")}</p>
        <Textarea
          rows={4}
          className="font-mono text-xs"
          placeholder="eyJhbGciOi…"
          value={code}
          onChange={(e) => setCode(e.target.value)}
        />
        <Button className="w-full" disabled={busy || !code.trim()} onClick={check}>
          {tr("Check code")}
        </Button>
        {result && (
          <div
            className={cn(
              "rounded-xl border p-4",
              granted ? "border-success/50 bg-success/10" : "border-destructive/50 bg-destructive/10",
            )}
          >
            <div className={cn("font-display text-2xl uppercase", granted ? "text-success" : "text-destructive")}>
              {granted ? tr("Entry granted") : tr("Entry denied")}
            </div>
            {result.user && <div className="mt-1 font-semibold">{result.user.fullName}</div>}
            {!granted && result.reason && <div className="text-sm">{tr(denyText[result.reason] ?? result.reason)}</div>}
            {granted && result.membership && (
              <div className="text-sm text-muted-foreground">
                {result.membership.plan?.name ?? tr("Membership")} ·{" "}
                {result.membership.visitsLeft === null
                  ? tr("Unlimited")
                  : `${tr("Visits left")}: ${result.membership.visitsLeft}`}
              </div>
            )}
            {granted && result.booking && (
              <div className="text-sm text-muted-foreground">
                {tr("Booking marked as attended")}: {result.booking.class.name}, {fmtTime(Date.parse(result.booking.class.startTime))}
              </div>
            )}
          </div>
        )}
      </div>
      <div className="panel p-5">
        <h2 className="mb-3 text-lg">{tr("Latest entries")}</h2>
        {visits.length === 0 ? (
          <p className="text-sm text-muted-foreground">{tr("No entries yet")}</p>
        ) : (
          <ul className="divide-y divide-border/50 text-sm">
            {visits.map((v) => (
              <li key={v.id} className="flex justify-between py-2">
                <span>{nameOf(v.userId)}</span>
                <span className="text-muted-foreground">
                  {new Date(v.checkedInAt).toLocaleString(locales[lang], { dateStyle: "short", timeStyle: "short" })}
                  {v.bookingId ? ` · ${tr("class")}` : ""}
                </span>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}

const emptyClass = { name: "", type: "", trainerId: "", start: "", durationMin: "60", room: "", capacity: "12" };

function Schedule({ canEdit, nameOf }: { canEdit: boolean; nameOf: (id: number) => string }) {
  const { tr, lang } = useApp();
  const [classes, setClasses] = useState<ApiClass[]>([]);
  const [trainers, setTrainers] = useState<ApiTrainer[]>([]);
  const [form, setForm] = useState<typeof emptyClass | null>(null);
  const [people, setPeople] = useState<{ c: ApiClass; list: ApiBooking[] } | null>(null);
  const [swap, setSwap] = useState<{ c: ApiClass; trainerId: string } | null>(null);

  const load = useCallback(() => {
    const from = new Date(Date.now() - 24 * 3600_000).toISOString();
    const to = new Date(Date.now() + 14 * 24 * 3600_000).toISOString();
    api<Page<ApiClass>>(`/classes?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}&limit=100`)
      .then((p) => setClasses(p.items))
      .catch((e) => toast.error(errorText(e)));
  }, []);
  useEffect(load, [load]);
  useEffect(() => {
    if (!canEdit) return;
    api<Page<ApiTrainer>>("/trainers?limit=100")
      .then((p) => setTrainers(p.items))
      .catch(() => setTrainers([]));
  }, [canEdit]);

  const create = async () => {
    if (!form) return;
    try {
      await api<ApiClass>("/classes", {
        method: "POST",
        json: {
          name: form.name.trim(),
          type: form.type.trim().toLowerCase(),
          trainerId: Number(form.trainerId),
          startTime: form.start ? new Date(form.start).toISOString() : null,
          durationMin: Number(form.durationMin),
          room: form.room.trim(),
          capacity: Number(form.capacity),
        },
      });
      toast.success(tr("Class created"));
      setForm(null);
      load();
    } catch (e) {
      toast.error(errorText(e));
    }
  };

  const cancel = async (c: ApiClass) => {
    try {
      await api<ApiClass>(`/classes/${c.id}/cancel`, { method: "POST", json: { reason: "Cancelled by the gym" } });
      toast.success(tr("Class cancelled"));
      load();
    } catch (e) {
      toast.error(errorText(e));
    }
  };

  const changeTrainer = async () => {
    if (!swap) return;
    try {
      await api<ApiClass>(`/classes/${swap.c.id}`, { method: "PATCH", json: { trainerId: Number(swap.trainerId) } });
      toast.success(tr("Trainer changed"));
      setSwap(null);
      load();
    } catch (e) {
      toast.error(
        e instanceof ApiError && e.code === "SCHEDULE_CONFLICT" ? tr("This trainer already has a class at this time.") : errorText(e),
      );
    }
  };

  const showPeople = async (c: ApiClass) => {
    try {
      setPeople({ c, list: await api<ApiBooking[]>(`/classes/${c.id}/bookings`) });
    } catch (e) {
      toast.error(errorText(e));
    }
  };

  const field = (k: keyof typeof emptyClass, label: string, type = "text") => (
    <label className="block space-y-1 text-xs text-muted-foreground">
      <span>{tr(label)}</span>
      <Input type={type} value={form?.[k] ?? ""} onChange={(e) => form && setForm({ ...form, [k]: e.target.value })} />
    </label>
  );

  return (
    <div className="panel p-5">
      <div className="mb-4 flex items-center gap-2">
        <h2 className="text-lg">{tr("Classes for the next 14 days")}</h2>
        {canEdit && (
          <Button className="ml-auto" onClick={() => setForm({ ...emptyClass, trainerId: String(trainers[0]?.id ?? "") })}>
            <Plus />
            {tr("Add class")}
          </Button>
        )}
      </div>
      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="border-b border-border text-left font-display text-[10px] uppercase text-primary">
              <th className="p-3">{tr("Class")}</th>
              <th className="p-3">{tr("Start")}</th>
              <th className="p-3">{tr("Hall")}</th>
              <th className="p-3">{tr("Trainer")}</th>
              <th className="p-3">{tr("Booked")}</th>
              <th className="p-3">{tr("Status")}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {classes.map((c) => {
              const upcoming = c.status === "SCHEDULED" && Date.parse(c.startTime) > Date.now();
              return (
                <tr key={c.id} className={cn("border-b border-border/50 hover:bg-muted", c.status === "CANCELLED" && "opacity-50")}>
                  <td className="p-3">
                    <div className="font-semibold">{tr(c.name)}</div>
                    <div className="text-xs text-muted-foreground">{c.type}</div>
                  </td>
                  <td className="p-3">
                    {new Date(c.startTime).toLocaleDateString(locales[lang])} {fmtTime(Date.parse(c.startTime))}
                  </td>
                  <td className="p-3">{tr(c.room)}</td>
                  <td className="p-3">{c.trainer?.fullName ?? "—"}</td>
                  <td className="p-3">
                    {c.bookedCount}/{c.capacity}
                  </td>
                  <td className="p-3">{tr(c.status)}</td>
                  <td className="p-3 text-right whitespace-nowrap">
                    <Button size="icon" variant="ghost" title={tr("Participants")} aria-label={tr("Participants")} onClick={() => showPeople(c)}>
                      <Users />
                    </Button>
                    {canEdit && upcoming && (
                      <Button
                        size="icon"
                        variant="ghost"
                        title={tr("Change trainer")}
                        aria-label={tr("Change trainer")}
                        onClick={() => setSwap({ c, trainerId: String(c.trainer?.id ?? trainers[0]?.id ?? "") })}
                      >
                        <UserCog />
                      </Button>
                    )}
                    {canEdit && upcoming && (
                      <Button size="icon" variant="ghost" title={tr("Cancel class")} aria-label={tr("Cancel class")} onClick={() => cancel(c)}>
                        <Ban />
                      </Button>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      <Dialog open={!!form} onOpenChange={(o) => !o && setForm(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle className="font-display uppercase">{tr("Add class")}</DialogTitle>
          </DialogHeader>
          {field("name", "Name")}
          {field("type", "Type (yoga, strength, hiit…)")}
          <label className="block space-y-1 text-xs text-muted-foreground">
            <span>{tr("Trainer")}</span>
            <select
              value={form?.trainerId ?? ""}
              onChange={(e) => form && setForm({ ...form, trainerId: e.target.value })}
              className="h-9 w-full rounded-md border border-input bg-muted px-3 text-sm text-foreground"
            >
              {trainers.map((tr0) => (
                <option key={tr0.id} value={tr0.id}>
                  {tr0.fullName}
                </option>
              ))}
            </select>
          </label>
          {field("start", "Start", "datetime-local")}
          <div className="grid grid-cols-3 gap-2">
            {field("durationMin", "Minutes", "number")}
            {field("capacity", "Capacity", "number")}
            {field("room", "Hall")}
          </div>
          <Button onClick={create}>{tr("Save")}</Button>
        </DialogContent>
      </Dialog>

      <Dialog open={!!swap} onOpenChange={(o) => !o && setSwap(null)}>
        <DialogContent className="max-w-sm">
          <DialogHeader>
            <DialogTitle className="font-display uppercase">{tr("Change trainer")}</DialogTitle>
          </DialogHeader>
          {swap && (
            <p className="text-sm text-muted-foreground">
              {tr(swap.c.name)} · {new Date(swap.c.startTime).toLocaleDateString(locales[lang])} {fmtTime(Date.parse(swap.c.startTime))}
            </p>
          )}
          <select
            value={swap?.trainerId ?? ""}
            onChange={(e) => swap && setSwap({ ...swap, trainerId: e.target.value })}
            className="h-9 w-full rounded-md border border-input bg-muted px-3 text-sm text-foreground"
          >
            {trainers.map((t) => (
              <option key={t.id} value={t.id}>
                {t.fullName}
                {t.specializations.length ? ` · ${t.specializations.join(", ")}` : ""}
              </option>
            ))}
          </select>
          <Button disabled={!swap || swap.trainerId === String(swap.c.trainer?.id)} onClick={changeTrainer}>
            {tr("Save")}
          </Button>
        </DialogContent>
      </Dialog>

      <Dialog open={!!people} onOpenChange={(o) => !o && setPeople(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle className="font-display uppercase">
              {people ? `${tr(people.c.name)} · ${fmtTime(Date.parse(people.c.startTime))}` : ""}
            </DialogTitle>
          </DialogHeader>
          {people && people.list.length === 0 && <p className="text-sm text-muted-foreground">{tr("No bookings yet")}</p>}
          <ul className="divide-y divide-border/50 text-sm">
            {people?.list.map((b) => (
              <li key={b.id} className="flex justify-between py-2">
                <span>{nameOf(b.clientId)}</span>
                <span className="text-muted-foreground">{tr(b.status)}</span>
              </li>
            ))}
          </ul>
        </DialogContent>
      </Dialog>
    </div>
  );
}

// TRAINER needs a trainer profile (POST /trainers), so plain role switching offers the other three.
const ROLES: ApiRole[] = ["CLIENT", "STAFF", "ADMIN"];

function UsersTab({ users, reload }: { users: ApiUser[]; reload: () => void }) {
  const { tr, user } = useApp();
  const [q, setQ] = useState("");

  const setRole = async (u: ApiUser, role: ApiRole) => {
    try {
      await api<ApiUser>(`/users/${u.id}/role`, { method: "PATCH", json: { role } });
      toast.success(tr("Saved"));
      reload();
    } catch (e) {
      toast.error(errorText(e));
    }
  };

  const shown = users.filter((u) => `${u.fullName} ${u.email} ${u.role}`.toLowerCase().includes(q.toLowerCase()));
  return (
    <div className="panel p-5">
      <Input placeholder={tr("Search…")} value={q} onChange={(e) => setQ(e.target.value)} className="mb-4 max-w-xs" />
      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="border-b border-border text-left font-display text-[10px] uppercase text-primary">
              <th className="p-3">{tr("Name")}</th>
              <th className="p-3">{tr("Email")}</th>
              <th className="p-3">{tr("Role")}</th>
            </tr>
          </thead>
          <tbody>
            {shown.map((u) => {
              const self = String(u.id) === user?.id;
              return (
                <tr key={u.id} className="border-b border-border/50 hover:bg-muted">
                  <td className="p-3">{u.fullName}</td>
                  <td className="p-3">{u.email}</td>
                  <td className="p-3">
                    {self || u.role === "TRAINER" ? (
                      <span className="text-muted-foreground">{u.role}</span>
                    ) : (
                      <select
                        value={u.role}
                        onChange={(e) => setRole(u, e.target.value as ApiRole)}
                        className="h-8 rounded-md border border-input bg-muted px-2 text-sm"
                      >
                        {ROLES.map((r) => (
                          <option key={r} value={r}>
                            {r}
                          </option>
                        ))}
                      </select>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </div>
  );
}

type ExerciseForm = { id: number; name: string; description: string; roles: Record<number, "PRIMARY" | "SECONDARY" | ""> };

function Exercises({ canEdit }: { canEdit: boolean }) {
  const { tr } = useApp();
  const [list, setList] = useState<ApiExercise[]>([]);
  const [groups, setGroups] = useState<ApiMuscleGroup[]>([]);
  const [form, setForm] = useState<ExerciseForm | null>(null);
  const load = useCallback(() => {
    api<ApiExercise[]>("/exercises")
      .then(setList)
      .catch((e) => toast.error(errorText(e)));
  }, []);
  useEffect(load, [load]);
  useEffect(() => {
    if (!canEdit) return;
    api<ApiMuscleGroup[]>("/muscle-groups")
      .then(setGroups)
      .catch(() => setGroups([]));
  }, [canEdit]);

  const edit = (x: ApiExercise) =>
    setForm({
      id: x.id,
      name: x.name,
      description: x.description ?? "",
      roles: Object.fromEntries(x.muscleGroups.map((m) => [m.id, m.role])),
    });

  const save = async () => {
    if (!form) return;
    const muscleGroups = Object.entries(form.roles)
      .filter(([, role]) => role)
      .map(([id, role]) => ({ muscleGroupId: Number(id), role }));
    if (!muscleGroups.some((m) => m.role === "PRIMARY")) {
      toast.error(tr("Choose at least one primary muscle group."));
      return;
    }
    try {
      await api<ApiExercise>(`/exercises/${form.id}`, {
        method: "PUT",
        json: { name: form.name.trim(), description: form.description.trim() || null, muscleGroups },
      });
      toast.success(tr("Exercise saved"));
      setForm(null);
      load();
    } catch (e) {
      toast.error(errorText(e));
    }
  };

  return (
    <div className="panel p-5">
      <h2 className="mb-1 text-lg">{tr("Exercise catalog")}</h2>
      <p className="mb-4 text-sm text-muted-foreground">{tr("From the database: each exercise with its primary and secondary muscle groups.")}</p>
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        {list.map((x) => (
          <div key={x.id} className="rounded-xl border border-border bg-muted/40 p-4">
            <div className="flex items-start gap-2">
              <div className="font-semibold">{tr(x.name)}</div>
              {canEdit && (
                <Button size="icon" variant="ghost" className="-mt-1 ml-auto size-7" title={tr("Edit")} aria-label={tr("Edit")} onClick={() => edit(x)}>
                  <Pencil />
                </Button>
              )}
            </div>
            {x.description && <div className="text-xs text-muted-foreground">{x.description}</div>}
            <div className="mt-2 flex flex-wrap gap-1">
              {x.muscleGroups
                .slice()
                .sort((a, b) => (a.role === b.role ? 0 : a.role === "PRIMARY" ? -1 : 1))
                .map((m) => (
                  <span
                    key={m.id}
                    className={cn(
                      "rounded-full px-2 py-0.5 text-[10px] uppercase",
                      m.role === "PRIMARY" ? "bg-primary text-primary-foreground" : "bg-muted text-muted-foreground",
                    )}
                  >
                    {tr(m.name)}
                  </span>
                ))}
            </div>
          </div>
        ))}
      </div>

      <Dialog open={!!form} onOpenChange={(o) => !o && setForm(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle className="font-display uppercase">{tr("Edit exercise")}</DialogTitle>
          </DialogHeader>
          <label className="block space-y-1 text-xs text-muted-foreground">
            <span>{tr("Name")}</span>
            <Input value={form?.name ?? ""} maxLength={150} onChange={(e) => form && setForm({ ...form, name: e.target.value })} />
          </label>
          <label className="block space-y-1 text-xs text-muted-foreground">
            <span>{tr("Description")}</span>
            <Textarea
              value={form?.description ?? ""}
              maxLength={1000}
              rows={2}
              onChange={(e) => form && setForm({ ...form, description: e.target.value })}
            />
          </label>
          <div className="space-y-1 text-xs text-muted-foreground">
            <span>{tr("Muscle groups")}</span>
            <div className="grid grid-cols-2 gap-2">
              {groups.map((g) => (
                <label key={g.id} className="flex items-center justify-between gap-2 rounded-md bg-muted px-2 py-1 text-sm text-foreground">
                  <span>{tr(g.name)}</span>
                  <select
                    value={form?.roles[g.id] ?? ""}
                    onChange={(e) =>
                      form && setForm({ ...form, roles: { ...form.roles, [g.id]: e.target.value as ExerciseForm["roles"][number] } })
                    }
                    className="rounded border border-input bg-background px-1 text-xs"
                  >
                    <option value="">—</option>
                    <option value="PRIMARY">{tr("Primary")}</option>
                    <option value="SECONDARY">{tr("Secondary")}</option>
                  </select>
                </label>
              ))}
            </div>
          </div>
          <Button disabled={!form?.name.trim()} onClick={save}>
            {tr("Save")}
          </Button>
        </DialogContent>
      </Dialog>
    </div>
  );
}
