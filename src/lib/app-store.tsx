import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { translate, type Language } from "@/lib/localization";
import { BADGES, EXERCISES, PLANS, exMuscle, type Exercise, type Plan, type PlanItem } from "@/lib/mock";

export type Lang = Language;
export type Role = "Member" | "Admin";
export type BookingStatus = "booked" | "confirmed" | "cancelled" | "missed";
export type FitnessLevel = "Beginner" | "Intermediate" | "Advanced";
export type FitnessGoal = "Weight Loss" | "Muscle Gain" | "Endurance";

export type UserProfile = {
  fullName: string;
  level: FitnessLevel;
  goal: FitnessGoal;
  lang: Lang;
};

export type StoredUser = {
  id: string;
  fullName: string;
  email: string;
  password: string;
  role: Role;
  membership: "Active" | "Expired";
  profile: UserProfile;
};

export type SessionUser = {
  id: string;
  name: string;
  email: string;
  role: Role;
  membership: "Active" | "Expired";
};

export type Slot = {
  id: string;
  title: string;
  hall: string;
  type: string;
  start: number;
  durMin: number;
  capacity: number;
  booked: number;
};

export type Booking = {
  id: string;
  userId: string;
  slotId: string;
  status: BookingStatus;
  createdAt: number;
  confirmedAt?: number;
};

export type WorkoutRow = PlanItem & { done: boolean[] };

export type ActiveWorkoutSession = {
  id: string;
  userId: string;
  planTitle?: string;
  status: "in_progress";
  startedAt: number;
  sec: number;
  rows: WorkoutRow[];
};

export type CompletedWorkoutSession = {
  id: string;
  userId: string;
  planTitle?: string;
  status: "completed";
  isFrozen: true;
  startedAt: number;
  finishedAt: number;
  durationSec: number;
  rows: WorkoutRow[];
  comment: string;
};

export type GamificationState = {
  xp: number;
  streak: number;
  lastActiveDay: string | null;
  unlockedBadgeIds: string[];
  processedEventIds: string[];
  qrCheckinsCount: number;
  earlyWorkoutsCount: number;
};

type AuthResult = { ok: true } | { ok: false; errorKey: string };

const dict = {
  dashboard: ["Dashboard", "Главная", "Басты бет"],
  schedule: ["Schedule", "Расписание", "Кесте"],
  bookings: ["My bookings", "Мои записи", "Жазылымдарым"],
  workouts: ["Workouts", "Тренировки", "Жаттығулар"],
  analytics: ["Analytics", "Аналитика", "Талдау"],
  assistant: ["AI Coach", "AI тренер", "AI жаттықтырушы"],
  profile: ["Profile", "Профиль", "Профиль"],
  admin: ["Admin panel", "Админ-панель", "Әкімші панелі"],
  logout: ["Logout", "Выйти", "Шығу"],
  search: ["Search slots, exercises, plans…", "Поиск слотов, упражнений, планов…", "Сабақтар, жаттығулар, жоспарлар іздеу…"],
  signIn: ["Sign in", "Войти", "Кіру"],
  createAccount: ["Create account", "Создать аккаунт", "Тіркелу"],
  loginHeadline: ["Train.\nCheck in.\nLevel up.", "ТРЕНИРУЙСЯ\nРЕГИСТРИРУЙСЯ.\nСТАНОВИСЬ ЛУЧШЕ.", "ЖАТТЫҚ.\nТІРКЕЛ.\nДЕҢГЕЙІҢДІ КӨТЕР."],
  loginDescription: ["Slots, QR check-in, live workouts, analytics and an AI coach — in one place.", "Запись на занятия, регистрация по QR, тренировки, аналитика и AI-тренер — в одном месте.", "Сабақтарға жазылу, QR арқылы тіркелу, жаттығулар, талдау және AI жаттықтырушы — бір жерде."],
  loginAdminTip: ["Admin demo: admin@musclespro.kz / admin123", "Демо-админ: admin@musclespro.kz / admin123", "Әкімші демо: admin@musclespro.kz / admin123"],
  bookSlot: ["Book slot", "Записаться", "Жазылу"],
  cancel: ["Cancel booking", "Отменить", "Бас тарту"],
  qrSoon: ["Opens 1h before start", "Откроется за 1 час до начала", "Басталуға 1 сағат қалғанда ашылады"],
  qrConfirm: ["Confirm via QR", "Подтвердить по QR", "QR арқылы растау"],
  spotsLeft: ["spots left", "мест свободно", "орын бос"],
  booked: ["Booked", "Записан", "Жазылды"],
  confirmed: ["Confirmed", "Подтверждено", "Расталды"],
  cancelled: ["Cancelled", "Отменено", "Бас тартылды"],
  missed: ["Missed", "Пропущено", "Өткізілді"],
  startWorkout: ["Start workout", "Начать тренировку", "Бастау"],
  finishWorkout: ["Finish workout", "Завершить", "Аяқтау"],
  saveComment: ["Save comment", "Сохранить комментарий", "Сақтау"],
  streak: ["day streak", "дней подряд", "күн қатарынан"],
} as const;
export type TKey = keyof typeof dict;
const idx: Record<Lang, number> = { EN: 0, RU: 1, KZ: 2 };

export const H = 3600_000;
const DAY_MS = 86_400_000;
const dayKey = (ms: number) => {
  const d = new Date(ms);
  return `${d.getFullYear()}-${d.getMonth() + 1}-${d.getDate()}`;
};

const mkSlots = (): Slot[] => {
  const t = Date.now();
  const r = (ms: number) => Math.round((t + ms) / 300_000) * 300_000;
  return [
    { id: "s1", title: "Power Lifting", hall: "Hall A", type: "Strength", start: r(0.6 * H), durMin: 60, capacity: 15, booked: 1 },
    { id: "s2", title: "HIIT Burn", hall: "Hall B", type: "Cardio", start: r(3 * H), durMin: 45, capacity: 20, booked: 14 },
    { id: "s3", title: "Yoga Flow", hall: "Studio", type: "Yoga", start: r(5 * H), durMin: 60, capacity: 12, booked: 12 },
    { id: "s4", title: "Crossfit WOD", hall: "Hall A", type: "Strength", start: r(26 * H), durMin: 60, capacity: 15, booked: 3 },
    { id: "s5", title: "Spin Class", hall: "Hall C", type: "Cardio", start: r(28 * H), durMin: 45, capacity: 18, booked: 7 },
    { id: "s6", title: "Mobility", hall: "Studio", type: "Yoga", start: r(50 * H), durMin: 50, capacity: 10, booked: 2 },
  ];
};

const DEFAULT_USERS: StoredUser[] = [
  {
    id: "u_admin",
    fullName: "Admin User",
    email: "admin@musclespro.kz",
    password: "admin123",
    role: "Admin",
    membership: "Active",
    profile: { fullName: "Admin User", level: "Advanced", goal: "Endurance", lang: "RU" },
  },
  {
    id: "u_member",
    fullName: "Dias Suleimenov",
    email: "member@musclespro.kz",
    password: "member123",
    role: "Member",
    membership: "Active",
    profile: { fullName: "Dias Suleimenov", level: "Intermediate", goal: "Muscle Gain", lang: "RU" },
  },
];

const defaultGamification = (): GamificationState => ({
  xp: 0,
  streak: 0,
  lastActiveDay: null,
  unlockedBadgeIds: [],
  processedEventIds: [],
  qrCheckinsCount: 0,
  earlyWorkoutsCount: 0,
});

const seedCompletedWorkouts = (userId: string): CompletedWorkoutSession[] => {
  const now = Date.now();
  return [
    {
      id: "w_seed_1",
      userId,
      planTitle: "Push Day — Chest & Shoulders",
      status: "completed",
      isFrozen: true,
      startedAt: now - 5 * DAY_MS - 3600_000,
      finishedAt: now - 5 * DAY_MS,
      durationSec: 3600,
      rows: [
        { exId: "e1", sets: 4, reps: 8, weight: 80, done: [true, true, true, true] },
        { exId: "e8", sets: 3, reps: 10, weight: 45, done: [true, true, true] },
        { exId: "e9", sets: 3, reps: 15, weight: 10, done: [true, true, true] },
      ],
      comment: "",
    },
    {
      id: "w_seed_2",
      userId,
      planTitle: "Pull Day — Back & Biceps",
      status: "completed",
      isFrozen: true,
      startedAt: now - 2 * DAY_MS - 3200_000,
      finishedAt: now - 2 * DAY_MS,
      durationSec: 3200,
      rows: [
        { exId: "e3", sets: 4, reps: 6, weight: 110, done: [true, true, true, true] },
        { exId: "e4", sets: 3, reps: 10, weight: 0, done: [true, true, true] },
        { exId: "e10", sets: 3, reps: 12, weight: 30, done: [true, true, true] },
      ],
      comment: "",
    },
  ];
};

const STORAGE_KEYS = {
  users: "musclespro_users_v1",
  sessionUserId: "musclespro_session_uid_v1",
  slots: "musclespro_slots_v1",
  exercises: "musclespro_exercises_v1",
  bookings: "musclespro_bookings_v1",
  plansByUser: "musclespro_plans_by_user_v1",
  completedByUser: "musclespro_completed_by_user_v1",
  activeByUser: "musclespro_active_by_user_v1",
  gamificationByUser: "musclespro_gamification_by_user_v1",
} as const;

function readJson<T>(key: string, fallback: T): T {
  if (typeof window === "undefined") return fallback;
  try {
    const raw = window.localStorage.getItem(key);
    return raw ? (JSON.parse(raw) as T) : fallback;
  } catch {
    return fallback;
  }
}

function writeJson<T>(key: string, value: T): void {
  if (typeof window === "undefined") return;
  try {
    window.localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // ignore storage quota errors
  }
}

function computeBadges(
  g: GamificationState,
  completed: CompletedWorkoutSession[],
  exercises: Exercise[],
): string[] {
  const next = new Set(g.unlockedBadgeIds);
  if (g.qrCheckinsCount >= 1) next.add("first_checkin");
  if (g.streak >= 7) next.add("iron_week");
  if (g.earlyWorkoutsCount >= 5) next.add("early_bird");
  if (completed.length >= 30) next.add("marathon");

  const lifted100 = completed.some((w) => w.rows.some((r) => r.weight >= 100));
  if (lifted100) next.add("centurion");

  const weekAgo = Date.now() - 7 * DAY_MS;
  const recentMuscles = new Set<string>();
  for (const w of completed) {
    if (w.finishedAt >= weekAgo) {
      for (const r of w.rows) {
        const m = exMuscle(r.exId, exercises);
        if (m) recentMuscles.add(m);
      }
    }
  }
  if (recentMuscles.size >= 5) next.add("all_rounder");

  return Array.from(next);
}

type Store = {
  lang: Lang;
  setLang: (l: Lang) => void;
  t: (k: TKey) => string;
  tr: (source: string) => string;
  user: SessionUser | null;
  users: StoredUser[];
  userProfile: UserProfile | null;
  login: (email: string, password: string) => AuthResult;
  register: (fullName: string, email: string, password: string, preferredLang?: Lang) => AuthResult;
  logout: () => void;
  updateProfile: (patch: Partial<UserProfile>) => void;
  xp: number;
  level: number;
  streak: number;
  unlockedBadgeIds: string[];
  awardEvent: (eventId: string, xpAmount: number, meta?: { kind?: "qr" | "workout"; finishedAt?: number }) => { awarded: boolean; streak: number; xp: number };
  slots: Slot[];
  setSlots: (next: Slot[] | ((prev: Slot[]) => Slot[])) => void;
  exercises: Exercise[];
  setExercises: (next: Exercise[] | ((prev: Exercise[]) => Exercise[])) => void;
  allBookings: Booking[];
  bookings: Booking[];
  book: (slotId: string) => void;
  cancelBooking: (id: string) => void;
  confirmBooking: (id: string) => boolean;
  adminSetBookingStatus: (bookingId: string, status: BookingStatus) => void;
  adminSetUserRole: (userId: string, role: Role) => void;
  adminSetUserMembership: (userId: string, membership: "Active" | "Expired") => void;
  adminAddUser: (u: Omit<StoredUser, "id" | "profile">) => void;
  adminDeleteUser: (userId: string) => void;
  plans: Plan[];
  setPlans: (next: Plan[] | ((prev: Plan[]) => Plan[])) => void;
  activeWorkout: ActiveWorkoutSession | null;
  startWorkout: (plan?: Plan) => void;
  updateActiveWorkout: (patch: Partial<Omit<ActiveWorkoutSession, "id" | "userId" | "status">>) => void;
  tickActiveWorkout: () => void;
  finishWorkout: (comment?: string) => CompletedWorkoutSession | null;
  completedWorkouts: CompletedWorkoutSession[];
  updateWorkoutComment: (workoutId: string, comment: string) => void;
};

const Ctx = createContext<Store | null>(null);

export function AppProvider({ children }: { children: ReactNode }) {
  const [users, setUsers] = useState<StoredUser[]>(() => {
    const saved = readJson<StoredUser[]>(STORAGE_KEYS.users, []);
    if (saved.length === 0) {
      writeJson(STORAGE_KEYS.users, DEFAULT_USERS);
      return DEFAULT_USERS;
    }
    return saved;
  });

  const [sessionUserId, setSessionUserId] = useState<string | null>(() =>
    readJson<string | null>(STORAGE_KEYS.sessionUserId, null),
  );

  const activeUserRecord = useMemo(
    () => users.find((u) => u.id === sessionUserId) ?? null,
    [users, sessionUserId],
  );

  const user: SessionUser | null = useMemo(() => {
    if (!activeUserRecord) return null;
    return {
      id: activeUserRecord.id,
      name: activeUserRecord.fullName,
      email: activeUserRecord.email,
      role: activeUserRecord.role,
      membership: activeUserRecord.membership,
    };
  }, [activeUserRecord]);

  const [lang, setLangState] = useState<Lang>(() => activeUserRecord?.profile.lang ?? "RU");

  const [slots, setSlotsState] = useState<Slot[]>(() => {
    const saved = readJson<Slot[] | null>(STORAGE_KEYS.slots, null);
    if (!saved || saved.length === 0) {
      const fresh = mkSlots();
      writeJson(STORAGE_KEYS.slots, fresh);
      return fresh;
    }
    return saved;
  });

  const [exercises, setExercisesState] = useState<Exercise[]>(() => {
    const saved = readJson<Exercise[] | null>(STORAGE_KEYS.exercises, null);
    if (!saved || saved.length === 0) {
      writeJson(STORAGE_KEYS.exercises, EXERCISES);
      return EXERCISES;
    }
    return saved;
  });

  const [allBookings, setAllBookings] = useState<Booking[]>(() => {
    const saved = readJson<Booking[] | null>(STORAGE_KEYS.bookings, null);
    if (saved !== null) return saved;
    const initial: Booking[] = [{ id: "b1", userId: "u_member", slotId: "s1", status: "booked", createdAt: Date.now() }];
    writeJson(STORAGE_KEYS.bookings, initial);
    return initial;
  });

  const [plansByUser, setPlansByUser] = useState<Record<string, Plan[]>>(() =>
    readJson<Record<string, Plan[]>>(STORAGE_KEYS.plansByUser, {}),
  );

  const [completedByUser, setCompletedByUser] = useState<Record<string, CompletedWorkoutSession[]>>(() => {
    const saved = readJson<Record<string, CompletedWorkoutSession[]>>(STORAGE_KEYS.completedByUser, {});
    if (!saved.u_member) {
      const seeded = { ...saved, u_member: seedCompletedWorkouts("u_member") };
      writeJson(STORAGE_KEYS.completedByUser, seeded);
      return seeded;
    }
    return saved;
  });

  const [activeByUser, setActiveByUser] = useState<Record<string, ActiveWorkoutSession | null>>(() =>
    readJson<Record<string, ActiveWorkoutSession | null>>(STORAGE_KEYS.activeByUser, {}),
  );

  const [gamificationByUser, setGamificationByUser] = useState<Record<string, GamificationState>>(() =>
    readJson<Record<string, GamificationState>>(STORAGE_KEYS.gamificationByUser, {}),
  );

  useEffect(() => {
    writeJson(STORAGE_KEYS.users, users);
  }, [users]);

  useEffect(() => {
    writeJson(STORAGE_KEYS.sessionUserId, sessionUserId);
    if (activeUserRecord?.profile.lang) {
      setLangState(activeUserRecord.profile.lang);
    }
  }, [sessionUserId, activeUserRecord]);

  useEffect(() => {
    writeJson(STORAGE_KEYS.slots, slots);
  }, [slots]);

  useEffect(() => {
    writeJson(STORAGE_KEYS.exercises, exercises);
  }, [exercises]);

  useEffect(() => {
    writeJson(STORAGE_KEYS.bookings, allBookings);
  }, [allBookings]);

  useEffect(() => {
    writeJson(STORAGE_KEYS.plansByUser, plansByUser);
  }, [plansByUser]);

  useEffect(() => {
    writeJson(STORAGE_KEYS.completedByUser, completedByUser);
  }, [completedByUser]);

  useEffect(() => {
    writeJson(STORAGE_KEYS.activeByUser, activeByUser);
  }, [activeByUser]);

  useEffect(() => {
    writeJson(STORAGE_KEYS.gamificationByUser, gamificationByUser);
  }, [gamificationByUser]);

  useEffect(() => {
    const sweepExpired = () => {
      const now = Date.now();
      setAllBookings((prev) => {
        let changed = false;
        const next = prev.map((b) => {
          if (b.status !== "booked") return b;
          const slot = slots.find((s) => s.id === b.slotId);
          if (slot && now >= slot.start) {
            changed = true;
            return { ...b, status: "missed" as BookingStatus };
          }
          return b;
        });
        return changed ? next : prev;
      });
    };
    sweepExpired();
    const timer = setInterval(sweepExpired, 15000);
    return () => clearInterval(timer);
  }, [slots]);

  const setLang = useCallback(
    (l: Lang) => {
      setLangState(l);
      if (!sessionUserId) return;
      setUsers((prev) =>
        prev.map((u) => (u.id === sessionUserId ? { ...u, profile: { ...u.profile, lang: l } } : u)),
      );
    },
    [sessionUserId],
  );

  const login = useCallback(
    (emailRaw: string, password: string): AuthResult => {
      const normalized = emailRaw.trim().toLowerCase();
      const found = users.find((u) => u.email.toLowerCase() === normalized);
      if (!found) {
        return { ok: false, errorKey: "Email not found / Неверная почта" };
      }
      if (found.password !== password) {
        return { ok: false, errorKey: "Incorrect password / Неверный пароль" };
      }
      setSessionUserId(found.id);
      setLangState(found.profile.lang);
      return { ok: true };
    },
    [users],
  );

  const register = useCallback(
    (fullNameRaw: string, emailRaw: string, password: string, preferredLang?: Lang): AuthResult => {
      const fullName = fullNameRaw.trim();
      const email = emailRaw.trim().toLowerCase();
      if (!fullName) {
        return { ok: false, errorKey: "Full name is required" };
      }
      if (users.some((u) => u.email.toLowerCase() === email)) {
        return { ok: false, errorKey: "Email already exists" };
      }
      const chosenLang = preferredLang ?? lang;
      const newUser: StoredUser = {
        id: `u_${crypto.randomUUID()}`,
        fullName,
        email,
        password,
        role: "Member",
        membership: "Active",
        profile: {
          fullName,
          level: "Beginner",
          goal: "Muscle Gain",
          lang: chosenLang,
        },
      };
      setUsers((prev) => [...prev, newUser]);
      setPlansByUser((prev) => ({ ...prev, [newUser.id]: PLANS }));
      setCompletedByUser((prev) => ({ ...prev, [newUser.id]: [] }));
      setGamificationByUser((prev) => ({ ...prev, [newUser.id]: defaultGamification() }));
      setSessionUserId(newUser.id);
      setLangState(chosenLang);
      return { ok: true };
    },
    [users, lang],
  );

  const logout = useCallback(() => {
    setSessionUserId(null);
  }, []);

  const updateProfile = useCallback(
    (patch: Partial<UserProfile>) => {
      if (!sessionUserId) return;
      setUsers((prev) =>
        prev.map((u) => {
          if (u.id !== sessionUserId) return u;
          const nextProfile = { ...u.profile, ...patch };
          return {
            ...u,
            fullName: nextProfile.fullName.trim() || u.fullName,
            profile: nextProfile,
          };
        }),
      );
      if (patch.lang) setLangState(patch.lang);
    },
    [sessionUserId],
  );

  const uid = sessionUserId ?? "";
  const gState = useMemo(
    () => (uid ? gamificationByUser[uid] ?? defaultGamification() : defaultGamification()),
    [uid, gamificationByUser],
  );
  const completedWorkouts = useMemo(
    () => (uid ? completedByUser[uid] ?? [] : []),
    [uid, completedByUser],
  );
  const activeWorkout = useMemo(
    () => (uid ? activeByUser[uid] ?? null : null),
    [uid, activeByUser],
  );
  const plans = useMemo(
    () => (uid ? plansByUser[uid] ?? PLANS : PLANS),
    [uid, plansByUser],
  );
  const bookings = useMemo(
    () => (uid ? allBookings.filter((b) => b.userId === uid) : []),
    [uid, allBookings],
  );

  const awardEvent = useCallback(
    (eventId: string, xpAmount: number, meta?: { kind?: "qr" | "workout"; finishedAt?: number }) => {
      if (!uid) return { awarded: false, streak: 0, xp: 0 };
      const current = gamificationByUser[uid] ?? defaultGamification();
      if (current.processedEventIds.includes(eventId)) {
        return { awarded: false, streak: current.streak, xp: current.xp };
      }

      const nowMs = meta?.finishedAt ?? Date.now();
      const todayKey = dayKey(nowMs);
      const yesterdayKey = dayKey(nowMs - DAY_MS);

      let nextStreak = current.streak;
      if (current.lastActiveDay === todayKey) {
        nextStreak = Math.max(1, current.streak);
      } else if (current.lastActiveDay === yesterdayKey) {
        nextStreak = current.streak + 1;
      } else {
        nextStreak = 1;
      }

      let qrCount = current.qrCheckinsCount;
      let earlyCount = current.earlyWorkoutsCount;
      if (meta?.kind === "qr") qrCount += 1;
      if (meta?.kind === "workout") {
        const hour = new Date(nowMs).getHours();
        if (hour < 9) earlyCount += 1;
      }

      const nextXp = current.xp + xpAmount;
      const updated: GamificationState = {
        ...current,
        xp: nextXp,
        streak: nextStreak,
        lastActiveDay: todayKey,
        processedEventIds: [...current.processedEventIds, eventId],
        qrCheckinsCount: qrCount,
        earlyWorkoutsCount: earlyCount,
      };
      updated.unlockedBadgeIds = computeBadges(updated, completedWorkouts, exercises);

      setGamificationByUser((prev) => ({ ...prev, [uid]: updated }));
      return { awarded: true, streak: nextStreak, xp: nextXp };
    },
    [uid, gamificationByUser, completedWorkouts, exercises],
  );

  const book = useCallback(
    (slotId: string) => {
      if (!uid) return;
      setAllBookings((prev) => [
        ...prev,
        { id: `b_${crypto.randomUUID()}`, userId: uid, slotId, status: "booked", createdAt: Date.now() },
      ]);
      setSlotsState((prev) => prev.map((s) => (s.id === slotId ? { ...s, booked: s.booked + 1 } : s)));
    },
    [uid],
  );

  const cancelBooking = useCallback(
    (id: string) => {
      if (!uid) return;
      const target = allBookings.find((b) => b.id === id && b.userId === uid);
      if (!target) return;
      setAllBookings((prev) => prev.map((b) => (b.id === id ? { ...b, status: "cancelled" } : b)));
      setSlotsState((prev) =>
        prev.map((s) => (s.id === target.slotId ? { ...s, booked: Math.max(0, s.booked - 1) } : s)),
      );
    },
    [uid, allBookings],
  );

  const confirmBooking = useCallback(
    (id: string): boolean => {
      if (!uid) return false;
      const target = allBookings.find((b) => b.id === id && b.userId === uid);
      if (!target || target.status !== "booked") return false;
      const slot = slots.find((s) => s.id === target.slotId);
      const now = Date.now();
      if (!slot || qrState(slot.start, now) !== "open") return false;

      setAllBookings((prev) =>
        prev.map((b) => (b.id === id ? { ...b, status: "confirmed", confirmedAt: now } : b)),
      );
      awardEvent(`qr_confirmed_${id}`, 50, { kind: "qr", finishedAt: now });
      return true;
    },
    [uid, allBookings, slots, awardEvent],
  );

  const adminSetBookingStatus = useCallback((bookingId: string, status: BookingStatus) => {
    setAllBookings((prev) => prev.map((b) => (b.id === bookingId ? { ...b, status } : b)));
    if (status === "confirmed") {
      setAllBookings((prev) => {
        const b = prev.find((x) => x.id === bookingId);
        if (!b) return prev;
        setGamificationByUser((gMap) => {
          const cur = gMap[b.userId] ?? defaultGamification();
          const ev = `qr_confirmed_${bookingId}`;
          if (cur.processedEventIds.includes(ev)) return gMap;
          const nextG: GamificationState = {
            ...cur,
            xp: cur.xp + 50,
            qrCheckinsCount: cur.qrCheckinsCount + 1,
            processedEventIds: [...cur.processedEventIds, ev],
          };
          nextG.unlockedBadgeIds = computeBadges(nextG, [], EXERCISES);
          return { ...gMap, [b.userId]: nextG };
        });
        return prev;
      });
    }
  }, []);

  const adminSetUserRole = useCallback((userId: string, role: Role) => {
    setUsers((prev) => prev.map((u) => (u.id === userId ? { ...u, role } : u)));
  }, []);

  const adminSetUserMembership = useCallback((userId: string, membership: "Active" | "Expired") => {
    setUsers((prev) => prev.map((u) => (u.id === userId ? { ...u, membership } : u)));
  }, []);

  const adminAddUser = useCallback((u: Omit<StoredUser, "id" | "profile">) => {
    const id = `u_${crypto.randomUUID()}`;
    const created: StoredUser = {
      ...u,
      id,
      profile: { fullName: u.fullName, level: "Intermediate", goal: "Muscle Gain", lang: "RU" },
    };
    setUsers((prev) => [...prev, created]);
    setPlansByUser((prev) => ({ ...prev, [id]: PLANS }));
    setCompletedByUser((prev) => ({ ...prev, [id]: [] }));
    setGamificationByUser((prev) => ({ ...prev, [id]: defaultGamification() }));
  }, []);

  const adminDeleteUser = useCallback(
    (userId: string) => {
      if (userId === sessionUserId) return;
      setUsers((prev) => prev.filter((u) => u.id !== userId));
    },
    [sessionUserId],
  );

  const setPlans = useCallback(
    (next: Plan[] | ((prev: Plan[]) => Plan[])) => {
      if (!uid) return;
      setPlansByUser((prev) => {
        const current = prev[uid] ?? PLANS;
        const resolved = typeof next === "function" ? next(current) : next;
        return { ...prev, [uid]: resolved };
      });
    },
    [uid],
  );

  const startWorkout = useCallback(
    (plan?: Plan) => {
      if (!uid) return;
      const rows: WorkoutRow[] = (plan?.items ?? []).map((i) => ({
        ...i,
        done: Array(i.sets).fill(false),
      }));
      const session: ActiveWorkoutSession = {
        id: `w_${crypto.randomUUID()}`,
        userId: uid,
        planTitle: plan?.title,
        status: "in_progress",
        startedAt: Date.now(),
        sec: 0,
        rows,
      };
      setActiveByUser((prev) => ({ ...prev, [uid]: session }));
    },
    [uid],
  );

  const updateActiveWorkout = useCallback(
    (patch: Partial<Omit<ActiveWorkoutSession, "id" | "userId" | "status">>) => {
      if (!uid) return;
      setActiveByUser((prev) => {
        const cur = prev[uid];
        if (!cur) return prev;
        return { ...prev, [uid]: { ...cur, ...patch } };
      });
    },
    [uid],
  );

  const tickActiveWorkout = useCallback(() => {
    if (!uid) return;
    setActiveByUser((prev) => {
      const cur = prev[uid];
      if (!cur || cur.status !== "in_progress") return prev;
      return { ...prev, [uid]: { ...cur, sec: cur.sec + 1 } };
    });
  }, [uid]);

  const finishWorkout = useCallback(
    (comment = ""): CompletedWorkoutSession | null => {
      if (!uid) return null;
      const cur = activeByUser[uid];
      if (!cur) return null;
      const finishedAt = Date.now();
      const durationSec = Math.max(cur.sec, Math.floor((finishedAt - cur.startedAt) / 1000));
      const completed: CompletedWorkoutSession = {
        id: cur.id,
        userId: uid,
        planTitle: cur.planTitle,
        status: "completed",
        isFrozen: true,
        startedAt: cur.startedAt,
        finishedAt,
        durationSec,
        rows: cur.rows,
        comment,
      };

      const nextCompleted = [completed, ...(completedByUser[uid] ?? [])];
      setCompletedByUser((prev) => ({ ...prev, [uid]: nextCompleted }));
      setActiveByUser((prev) => ({ ...prev, [uid]: null }));

      const prevG = gamificationByUser[uid] ?? defaultGamification();
      const evId = `workout_completed_${completed.id}`;
      if (!prevG.processedEventIds.includes(evId)) {
        const todayKey = dayKey(finishedAt);
        const yesterdayKey = dayKey(finishedAt - DAY_MS);
        const nextStreak =
          prevG.lastActiveDay === todayKey
            ? Math.max(1, prevG.streak)
            : prevG.lastActiveDay === yesterdayKey
              ? prevG.streak + 1
              : 1;
        const earlyCount = prevG.earlyWorkoutsCount + (new Date(finishedAt).getHours() < 9 ? 1 : 0);
        const updatedG: GamificationState = {
          ...prevG,
          xp: prevG.xp + 100,
          streak: nextStreak,
          lastActiveDay: todayKey,
          earlyWorkoutsCount: earlyCount,
          processedEventIds: [...prevG.processedEventIds, evId],
        };
        updatedG.unlockedBadgeIds = computeBadges(updatedG, nextCompleted, exercises);
        setGamificationByUser((prev) => ({ ...prev, [uid]: updatedG }));
      }

      return completed;
    },
    [uid, activeByUser, completedByUser, gamificationByUser, exercises],
  );

  const updateWorkoutComment = useCallback(
    (workoutId: string, comment: string) => {
      if (!uid) return;
      setCompletedByUser((prev) => ({
        ...prev,
        [uid]: (prev[uid] ?? []).map((w) => (w.id === workoutId ? { ...w, comment } : w)),
      }));
    },
    [uid],
  );

  const unlockedBadgeIds = useMemo(
    () => computeBadges(gState, completedWorkouts, exercises),
    [gState, completedWorkouts, exercises],
  );

  const store: Store = {
    lang,
    setLang,
    t: (k) => dict[k][idx[lang]] ?? dict[k][0],
    tr: (source) => translate(source, lang),
    user,
    users,
    userProfile: activeUserRecord?.profile ?? null,
    login,
    register,
    logout,
    updateProfile,
    xp: gState.xp,
    level: Math.floor(gState.xp / 500) + 1,
    streak: gState.streak,
    unlockedBadgeIds,
    awardEvent,
    slots,
    setSlots: setSlotsState,
    exercises,
    setExercises: setExercisesState,
    allBookings,
    bookings,
    book,
    cancelBooking,
    confirmBooking,
    adminSetBookingStatus,
    adminSetUserRole,
    adminSetUserMembership,
    adminAddUser,
    adminDeleteUser,
    plans,
    setPlans,
    activeWorkout,
    startWorkout,
    updateActiveWorkout,
    tickActiveWorkout,
    finishWorkout,
    completedWorkouts,
    updateWorkoutComment,
  };

  return <Ctx.Provider value={store}>{children}</Ctx.Provider>;
}

export const useApp = () => {
  const c = useContext(Ctx);
  if (!c) throw new Error("useApp outside provider");
  return c;
};

/** QR check-in window: [start - 60m, start) */
export type QrState = "too_early" | "open" | "closed";
export function qrState(start: number, nowMs: number): QrState {
  if (nowMs < start - H) return "too_early";
  if (nowMs < start) return "open";
  return "closed";
}

export function canBook(slot: Slot, bookings: Booking[], all: Slot[], nowMs: number) {
  if (slot.booked >= slot.capacity || nowMs >= slot.start) return false;
  const active = bookings.filter((b) => b.status === "booked" || b.status === "confirmed");
  return !active.some((b) => {
    const o = all.find((s) => s.id === b.slotId);
    if (!o) return false;
    return (
      o.id === slot.id ||
      (slot.start < o.start + o.durMin * 60_000 && o.start < slot.start + slot.durMin * 60_000)
    );
  });
}

export const fmtTime = (ms: number) =>
  new Date(ms).toLocaleTimeString("ru-RU", { hour: "2-digit", minute: "2-digit" });
