import { useState } from "react";
import { createFileRoute } from "@tanstack/react-router";
import { Pencil, Plus, Trash2 } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { PageTitle } from "@/components/AppShell";
import { fmtTime, useApp, type BookingStatus, type Role, type Slot } from "@/lib/app-store";
import { MUSCLES, type MuscleGroup } from "@/lib/mock";
import { pageHead } from "@/lib/head";
import { newId } from "@/lib/utils";

export const Route = createFileRoute("/admin")({
  head: pageHead("Admin panel", "Manage slots, exercises, users, QR bookings and XP rules."),
  component: Admin,
});

type Rec = Record<string, string>;

function Admin() {
  const {
    t,
    tr,
    user,
    users,
    slots,
    setSlots,
    exercises,
    setExercises,
    allBookings,
    adminSetBookingStatus,
    adminSetUserRole,
    adminSetUserMembership,
    adminAddUser,
    adminDeleteUser,
  } = useApp();

  const [tab, setTab] = useState("Schedule Slots");
  const [q, setQ] = useState("");
  const [editing, setEditing] = useState<{ i: number; rec: Rec } | null>(null);

  if (user?.role !== "Admin") {
    return <p className="text-muted-foreground">{tr("Access denied.")}</p>;
  }

  const tabs = ["Schedule Slots", "Exercises & Muscles", "Users & Memberships", "QR Bookings"];

  const rows: Rec[] =
    tab === "Schedule Slots"
      ? slots.map((s) => ({
          id: s.id,
          Title: s.title,
          Hall: s.hall,
          Start: `${new Date(s.start).toLocaleDateString()} ${fmtTime(s.start)}`,
          Capacity: `${s.booked}/${s.capacity}`,
        }))
      : tab === "Exercises & Muscles"
        ? exercises.map((e) => ({ id: e.id, Exercise: e.name, Muscle: e.muscle }))
        : tab === "Users & Memberships"
          ? users.map((u) => ({
              id: u.id,
              Name: u.fullName,
              Email: u.email,
              Role: u.role,
              Membership: u.membership,
            }))
          : allBookings.map((b) => ({
              id: b.id,
              Booking: b.id.slice(0, 8),
              Slot: slots.find((s) => s.id === b.slotId)?.title ?? b.slotId,
              Status: b.status,
            }));

  const cols =
    tab === "Schedule Slots"
      ? ["Title", "Hall", "Start", "Capacity"]
      : tab === "Exercises & Muscles"
        ? ["Exercise", "Muscle"]
        : tab === "Users & Memberships"
          ? ["Name", "Email", "Role", "Membership"]
          : ["Booking", "Slot", "Status"];

  const shown = rows
    .map((r, i) => ({ r, i }))
    .filter(({ r }) =>
      cols
        .map((c) => tr(r[c] ?? ""))
        .join(" ")
        .toLowerCase()
        .includes(q.toLowerCase()),
    );

  const handleDelete = (row: Rec) => {
    if (tab === "Schedule Slots") {
      setSlots((prev) => prev.filter((s) => s.id !== row.id));
    } else if (tab === "Exercises & Muscles") {
      setExercises((prev) => prev.filter((e) => e.id !== row.id));
    } else if (tab === "Users & Memberships") {
      if (row.id === user.id) {
        toast.error(tr("Access denied."));
        return;
      }
      adminDeleteUser(row.id);
    }
    toast.success(tr("Saved"));
  };

  const save = () => {
    if (!editing) return;
    const { i, rec } = editing;

    if (tab === "Schedule Slots") {
      const capParts = (rec.Capacity ?? "0/15").split("/");
      const booked = Math.max(0, Number(capParts[0]) || 0);
      const capacity = Math.max(1, Number(capParts[1] ?? capParts[0]) || 15);
      if (i < 0) {
        const newSlot: Slot = {
          id: `s_${newId()}`,
          title: rec.Title || "Power Lifting",
          hall: rec.Hall || "Hall A",
          type: "Strength",
          start: Date.now() + 3600_000,
          durMin: 60,
          capacity,
          booked,
        };
        setSlots((prev) => [...prev, newSlot]);
      } else {
        setSlots((prev) =>
          prev.map((s) =>
            s.id === rec.id
              ? { ...s, title: rec.Title ?? s.title, hall: rec.Hall ?? s.hall, booked, capacity }
              : s,
          ),
        );
      }
    } else if (tab === "Exercises & Muscles") {
      const m: MuscleGroup = (MUSCLES as readonly string[]).includes(rec.Muscle ?? "")
        ? (rec.Muscle as MuscleGroup)
        : "Chest";
      if (i < 0) {
        setExercises((prev) => [...prev, { id: `e_${newId()}`, name: rec.Exercise || "Bench Press", muscle: m }]);
      } else {
        setExercises((prev) =>
          prev.map((e) => (e.id === rec.id ? { ...e, name: rec.Exercise ?? e.name, muscle: m } : e)),
        );
      }
    } else if (tab === "Users & Memberships") {
      const role: Role = rec.Role === "Admin" ? "Admin" : "Member";
      const membership: "Active" | "Expired" = rec.Membership === "Expired" ? "Expired" : "Active";
      if (i < 0) {
        adminAddUser({
          fullName: rec.Name || "Member",
          email: rec.Email || `member_${Date.now()}@musclespro.kz`,
          password: "member123",
          role,
          membership,
        });
      } else {
        adminSetUserRole(rec.id, role);
        adminSetUserMembership(rec.id, membership);
      }
    } else if (tab === "QR Bookings") {
      const st = (rec.Status ?? "booked") as BookingStatus;
      if (["booked", "confirmed", "cancelled", "missed"].includes(st)) {
        adminSetBookingStatus(rec.id, st);
      }
    }

    setEditing(null);
    toast.success(tr("Saved"));
  };

  return (
    <>
      <PageTitle title={t("admin")} />
      <div className="mb-4 flex flex-wrap gap-2">
        {tabs.map((k) => (
          <Button
            key={k}
            variant="chip"
            size="sm"
            data-active={tab === k}
            onClick={() => {
              setTab(k);
              setQ("");
            }}
          >
            {tr(k)}
          </Button>
        ))}
      </div>
      <div className="panel p-5">
        <div className="mb-4 flex gap-2">
          <Input placeholder={tr("Search…")} value={q} onChange={(e) => setQ(e.target.value)} className="max-w-xs" />
          {tab !== "QR Bookings" && (
            <Button
              className="ml-auto"
              onClick={() => setEditing({ i: -1, rec: Object.fromEntries(cols.map((c) => [c, ""])) })}
            >
              <Plus />
              {tr("Add new")}
            </Button>
          )}
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-border text-left font-display text-[10px] uppercase text-primary">
                {cols.map((c) => (
                  <th key={c} className="p-3">
                    {tr(c)}
                  </th>
                ))}
                <th />
              </tr>
            </thead>
            <tbody>
              {shown.map(({ r, i }) => (
                <tr key={r.id ?? i} className="border-b border-border/50 hover:bg-muted">
                  {cols.map((c) => (
                    <td key={c} className="p-3">
                      {["Name", "Email", "Booking"].includes(c) ? r[c] : tr(r[c] ?? "")}
                    </td>
                  ))}
                  <td className="p-3 text-right">
                    <Button
                      size="icon"
                      variant="ghost"
                      title={tr("Edit")}
                      aria-label={tr("Edit")}
                      onClick={() => setEditing({ i, rec: { ...r } })}
                    >
                      <Pencil />
                    </Button>
                    {tab !== "QR Bookings" && (
                      <Button
                        size="icon"
                        variant="ghost"
                        title={tr("Delete")}
                        aria-label={tr("Delete")}
                        onClick={() => handleDelete(r)}
                      >
                        <Trash2 />
                      </Button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
      <Dialog open={!!editing} onOpenChange={(o) => !o && setEditing(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle className="font-display uppercase">{tr(editing?.i === -1 ? "Add new" : "Edit")}</DialogTitle>
          </DialogHeader>
          {editing &&
            cols.map((c) => (
              <Input
                key={c}
                placeholder={tr(c)}
                value={editing.rec[c] ?? ""}
                onChange={(e) => setEditing({ ...editing, rec: { ...editing.rec, [c]: e.target.value } })}
              />
            ))}
          <Button onClick={save}>{tr("Save")}</Button>
        </DialogContent>
      </Dialog>
    </>
  );
}
