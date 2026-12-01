export const MUSCLES = ["Chest", "Back", "Legs", "Shoulders", "Arms"] as const;
export type MuscleGroup = (typeof MUSCLES)[number];

export type Exercise = { id: string; name: string; muscle: MuscleGroup };

export const EXERCISES: Exercise[] = [
  { id: "e1", name: "Bench Press", muscle: "Chest" },
  { id: "e2", name: "Incline Dumbbell Press", muscle: "Chest" },
  { id: "e3", name: "Deadlift", muscle: "Back" },
  { id: "e4", name: "Pull-up", muscle: "Back" },
  { id: "e5", name: "Hyperextension", muscle: "Back" },
  { id: "e6", name: "Squat", muscle: "Legs" },
  { id: "e7", name: "Leg Press", muscle: "Legs" },
  { id: "e8", name: "Overhead Press", muscle: "Shoulders" },
  { id: "e9", name: "Lateral Raise", muscle: "Shoulders" },
  { id: "e10", name: "Barbell Curl", muscle: "Arms" },
  { id: "e11", name: "Triceps Pushdown", muscle: "Arms" },
];

export type PlanItem = { exId: string; sets: number; reps: number; weight: number };
export type Plan = { id: string; title: string; items: PlanItem[] };

export const PLANS: Plan[] = [
  { id: "p1", title: "Push Day — Chest & Shoulders", items: [{ exId: "e1", sets: 4, reps: 8, weight: 80 }, { exId: "e8", sets: 3, reps: 10, weight: 45 }, { exId: "e9", sets: 3, reps: 15, weight: 10 }] },
  { id: "p2", title: "Pull Day — Back & Biceps", items: [{ exId: "e3", sets: 4, reps: 5, weight: 120 }, { exId: "e4", sets: 3, reps: 10, weight: 0 }, { exId: "e10", sets: 3, reps: 12, weight: 30 }] },
  { id: "p3", title: "Leg Day", items: [{ exId: "e6", sets: 5, reps: 5, weight: 100 }, { exId: "e7", sets: 3, reps: 12, weight: 180 }] },
];

export type BadgeDef = {
  id: string;
  name: string;
  desc: string;
  unlockedByDefault?: boolean;
};

export const BADGES: BadgeDef[] = [
  { id: "first_checkin", name: "First Check-in", desc: "Confirm your first booking via QR", unlockedByDefault: false },
  { id: "iron_week", name: "Iron Week", desc: "7-day streak" },
  { id: "centurion", name: "Centurion", desc: "Lift 100 kg in any exercise" },
  { id: "early_bird", name: "Early Bird", desc: "5 workouts before 9:00" },
  { id: "marathon", name: "Marathon", desc: "30 completed workouts" },
  { id: "all_rounder", name: "All-rounder", desc: "Train all 5 muscle groups in a week" },
];

export const exName = (id: string, catalog?: Exercise[]) =>
  (catalog ?? EXERCISES).find((e) => e.id === id)?.name ?? id;

export const exMuscle = (id: string, catalog?: Exercise[]): MuscleGroup | undefined =>
  (catalog ?? EXERCISES).find((e) => e.id === id)?.muscle;
