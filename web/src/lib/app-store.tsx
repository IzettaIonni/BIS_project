import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { translate, type Language } from "@/lib/localization";
import { toast } from "sonner";
import { api, ApiError, errorText, hasSession, setErrorLanguage, setTokens, type ApiBooking, type ApiClass, type ApiExercise, type ApiMembership, type ApiRole, type ApiUser, type CheckInResult, type Page, type TokenPair } from "@/lib/api";
import { BADGES, EXERCISES, MUSCLES, PLANS, exMuscle, type Exercise, type MuscleGroup, type Plan, type PlanItem } from "@/lib/mock";
import { newId } from "@/lib/utils";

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
  loginAdminTip: ["Demo: client@gym.kz / admin@gym.kz, password password123", "Демо: client@gym.kz / admin@gym.kz, пароль password123", "Демо: client@gym.kz / admin@gym.kz, құпиясөз password123"],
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
  /** true until the first schedule/bookings load after sign-in finishes */
  loading: boolean;
  /** current membership from the backend, null when none */
  membershipInfo: MembershipInfo | null;
  /** one-time QR token for check-in (POST /access/qr-token) */
  issueQrToken: () => Promise<string | null>;
  buyMembership: (planId: number) => Promise<boolean>;
  /** Backend role of the signed-in user (the UI only knows Member / Admin). */
  apiRole: ApiRole | null;
  /** true once the stored session (if any) has been checked against the backend */
  authReady: boolean;
  users: StoredUser[];
  userProfile: UserProfile | null;
  login: (email: string, password: string) => Promise<AuthResult>;
  register: (fullName: string, email: string, password: string, preferredLang?: Lang) => Promise<AuthResult>;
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
  book: (slotId: string) => Promise<boolean>;
  cancelBooking: (id: string) => Promise<void>;
  confirmBooking: (id: string, token: string) => Promise<boolean>;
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

export type MembershipInfo = { plan: string; status: string; visitsLeft: number | null; endDate: string };

const Ctx = createContext<Store | null>(null);

// ── Backend mapping (contract: gym-booking-api.yaml) ──
const ROLE_MAP: Record<ApiRole, Role> = { CLIENT: "Member", TRAINER: "Member", STAFF: "Admin", ADMIN: "Admin" };
const BOOKING_STATUS: Record<ApiBooking["status"], BookingStatus> = {
  BOOKED: "booked",
  ATTENDED: "confirmed",
  CANCELLED: "cancelled",
  NO_SHOW: "missed",
};
const LANG_KEY = "musclespro_lang_v2";
const PROFILE_KEY = "musclespro_profile_by_user_v2";

const toSlot = (c: ApiClass): Slot => ({
  id: String(c.id),
  title: c.name,
  hall: c.room,
  type: c.type,
  start: Date.parse(c.startTime),
  durMin: c.durationMin,
  capacity: c.capacity,
  booked: c.bookedCount,
});
const toBooking = (b: ApiBooking): Booking => ({
  id: String(b.id),
  userId: String(b.clientId),
  slotId: String(b.class.id),
  status: BOOKING_STATUS[b.status],
  createdAt: Date.parse(b.bookedAt),
  confirmedAt: b.checkedInAt ? Date.parse(b.checkedInAt) : undefined,
});
const defaultProfile = (fullName: string, lang: Lang): UserProfile => ({ fullName, level: "Intermediate", goal: "Muscle Gain", lang });
const toStoredUser = (u: ApiUser): StoredUser => ({
  id: String(u.id),
  fullName: u.fullName,
  email: u.email,
  password: "",
  role: ROLE_MAP[u.role],
  membership: "Active",
  profile: defaultProfile(u.fullName, "RU"),
});

export function AppProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<ApiUser | null>(null);
  const [authReady, setAuthReady] = useState(() => !hasSession());
  const [membership, setMembership] = useState<"Active" | "Expired">("Expired");
  const [membershipInfo, setMembershipInfo] = useState<MembershipInfo | null>(null);
  const [loading, setLoading] = useState(false);
  const [users, setUsers] = useState<StoredUser[]>([]);
  const [slots, setSlotsState] = useState<Slot[]>([]);
  const [allBookings, setAllBookings] = useState<Booking[]>([]);
  const [lang, setLangState] = useState<Lang>(() => readJson<Lang>(LANG_KEY, "RU"));
  const [profiles, setProfiles] = useState<Record<string, UserProfile>>(() =>
    readJson<Record<string, UserProfile>>(PROFILE_KEY, {}),
  );

  const sessionUserId = me ? String(me.id) : null;

  const activeUserRecord: StoredUser | null = useMemo(() => {
    if (!me) return null;
    return {
      ...toStoredUser(me),
      membership,
      profile: profiles[String(me.id)] ?? defaultProfile(me.fullName, lang),
    };
  }, [me, membership, profiles, lang]);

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

  // Exercises, plans, workouts and gamification have no backend yet: they stay in localStorage.
  const [exercises, setExercisesState] = useState<Exercise[]>(() => {
    const saved = readJson<Exercise[] | null>(STORAGE_KEYS.exercises, null);
    return saved && saved.length > 0 ? saved : EXERCISES;
  });
  const [plansByUser, setPlansByUser] = useState<Record<string, Plan[]>>(() =>
    readJson<Record<string, Plan[]>>(STORAGE_KEYS.plansByUser, {}),
  );
  const [completedByUser, setCompletedByUser] = useState<Record<string, CompletedWorkoutSession[]>>(() =>
    readJson<Record<string, CompletedWorkoutSession[]>>(STORAGE_KEYS.completedByUser, {}),
  );
  const [activeByUser, setActiveByUser] = useState<Record<string, ActiveWorkoutSession | null>>(() =>
    readJson<Record<string, ActiveWorkoutSession | null>>(STORAGE_KEYS.activeByUser, {}),
  );
  const [gamificationByUser, setGamificationByUser] = useState<Record<string, GamificationState>>(() =>
    readJson<Record<string, GamificationState>>(STORAGE_KEYS.gamificationByUser, {}),
  );

  useEffect(() => {
    writeJson(LANG_KEY, lang);
    setErrorLanguage(lang);
  }, [lang]);
  useEffect(() => writeJson(PROFILE_KEY, profiles), [profiles]);
  useEffect(() => writeJson(STORAGE_KEYS.exercises, exercises), [exercises]);
  useEffect(() => writeJson(STORAGE_KEYS.plansByUser, plansByUser), [plansByUser]);
  useEffect(() => writeJson(STORAGE_KEYS.completedByUser, completedByUser), [completedByUser]);
  useEffect(() => writeJson(STORAGE_KEYS.activeByUser, activeByUser), [activeByUser]);
  useEffect(() => writeJson(STORAGE_KEYS.gamificationByUser, gamificationByUser), [gamificationByUser]);

  // Exercise catalog comes from the backend (/exercises). Built-in plans refer to the demo ids (e1…),
  // so a database exercise with the same name keeps that id; demo-only exercises stay after it.
  useEffect(() => {
    api<ApiExercise[]>("/exercises")
      .then((list) => {
        if (list.length === 0) return;
        const demoByName = new Map(EXERCISES.map((e) => [e.name.toLowerCase(), e]));
        const fromDb: Exercise[] = list.map((x) => {
          const primary = (x.muscleGroups.find((m) => m.role === "PRIMARY") ?? x.muscleGroups[0])?.name;
          const muscle: MuscleGroup = (MUSCLES as readonly string[]).includes(primary ?? "") ? (primary as MuscleGroup) : "Chest";
          return { id: demoByName.get(x.name.toLowerCase())?.id ?? `db${x.id}`, name: x.name, muscle };
        });
        const dbNames = new Set(fromDb.map((e) => e.name.toLowerCase()));
        setExercisesState([...fromDb, ...EXERCISES.filter((e) => !dbNames.has(e.name.toLowerCase()))]);
      })
      .catch(() => undefined);
  }, []);

  const loadMembership = useCallback(async () => {
    try {
      const ms = await api<ApiMembership[]>("/users/me/memberships");
      const current = ms.find((m) => m.status === "ACTIVE") ?? ms.find((m) => m.status === "FROZEN") ?? null;
      setMembership(current?.status === "ACTIVE" ? "Active" : "Expired");
      setMembershipInfo(
        current && {
          plan: current.plan?.name ?? "—",
          status: current.status,
          visitsLeft: current.visitsLeft,
          endDate: current.endDate,
        },
      );
    } catch {
      setMembership("Expired");
      setMembershipInfo(null);
    }
  }, []);

  /** Demo purchase: no payment step, the membership starts today (POST /memberships). */
  const buyMembership = useCallback(
    async (planId: number): Promise<boolean> => {
      try {
        await api<ApiMembership>("/memberships", { method: "POST", json: { planId } });
        await loadMembership();
        return true;
      } catch (e) {
        toast.error(errorText(e));
        return false;
      }
    },
    [loadMembership],
  );

  const loadSchedule = useCallback(async () => {
    const from = new Date(Date.now() - 3 * H).toISOString();
    const to = new Date(Date.now() + 7 * DAY_MS).toISOString();
    const [classes, mine] = await Promise.all([
      api<Page<ApiClass>>(`/classes?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}&limit=100`),
      api<Page<ApiBooking>>("/users/me/bookings?limit=100"),
    ]);
    const list = classes.items.filter((c) => c.status === "SCHEDULED").map(toSlot);
    const known = new Set(list.map((s) => s.id));
    // Classes from my bookings outside the window still need a slot to render.
    for (const b of mine.items) {
      if (!known.has(String(b.class.id))) {
        list.push(toSlot(b.class));
        known.add(String(b.class.id));
      }
    }
    setSlotsState(list);
    setAllBookings(mine.items.map(toBooking));
  }, []);

  const loadAll = useCallback(
    async (u: ApiUser) => {
      setLoading(true);
      try {
        await loadSchedule();
      } catch (e) {
        toast.error(errorText(e));
      } finally {
        setLoading(false);
      }
      await loadMembership();
      if (u.role === "ADMIN") {
        try {
          const page = await api<Page<ApiUser>>("/users?limit=100");
          setUsers(page.items.map(toStoredUser));
        } catch (e) {
          toast.error(errorText(e));
        }
      }
    },
    [loadSchedule, loadMembership],
  );

  useEffect(() => {
    if (!hasSession()) return;
    api<ApiUser>("/users/me")
      .then((u) => {
        setMe(u);
        return loadAll(u);
      })
      .catch(() => setTokens(null))
      .finally(() => setAuthReady(true));
  }, [loadAll]);

  const setLang = useCallback(
    (l: Lang) => {
      setLangState(l);
      if (!sessionUserId || !me) return;
      setProfiles((prev) => ({
        ...prev,
        [sessionUserId]: { ...(prev[sessionUserId] ?? defaultProfile(me.fullName, l)), lang: l },
      }));
    },
    [sessionUserId, me],
  );

  const startSession = useCallback(
    async (pair: TokenPair) => {
      setTokens({ accessToken: pair.accessToken, refreshToken: pair.refreshToken });
      setMe(pair.user);
      await loadAll(pair.user);
    },
    [loadAll],
  );

  const login = useCallback(
    async (emailRaw: string, password: string): Promise<AuthResult> => {
      try {
        const pair = await api<TokenPair>("/auth/login", { method: "POST", json: { email: emailRaw.trim(), password } });
        await startSession(pair);
        return { ok: true };
      } catch (e) {
        if (e instanceof ApiError && e.status === 401) {
          return { ok: false, errorKey: "Incorrect email or password / Неверная почта или пароль" };
        }
        return { ok: false, errorKey: errorText(e) };
      }
    },
    [startSession],
  );

  const register = useCallback(
    async (fullNameRaw: string, emailRaw: string, password: string, preferredLang?: Lang): Promise<AuthResult> => {
      const fullName = fullNameRaw.trim();
      if (!fullName) return { ok: false, errorKey: "Full name is required" };
      try {
        const pair = await api<TokenPair>("/auth/register", {
          method: "POST",
          json: { fullName, email: emailRaw.trim(), password },
        });
        const chosenLang = preferredLang ?? lang;
        setProfiles((prev) => ({ ...prev, [String(pair.user.id)]: defaultProfile(fullName, chosenLang) }));
        setLangState(chosenLang);
        await startSession(pair);
        return { ok: true };
      } catch (e) {
        if (e instanceof ApiError && e.code === "EMAIL_TAKEN") return { ok: false, errorKey: "Email already exists" };
        return { ok: false, errorKey: errorText(e) };
      }
    },
    [lang, startSession],
  );

  const logout = useCallback(() => {
    api("/auth/logout", { method: "POST" }).catch(() => undefined);
    setTokens(null);
    setMe(null);
    setUsers([]);
    setMembershipInfo(null);
    setSlotsState([]);
    setAllBookings([]);
  }, []);

  const updateProfile = useCallback(
    (patch: Partial<UserProfile>) => {
      if (!sessionUserId || !me) return;
      setProfiles((prev) => ({
        ...prev,
        [sessionUserId]: { ...(prev[sessionUserId] ?? defaultProfile(me.fullName, lang)), ...patch },
      }));
      if (patch.lang) setLangState(patch.lang);
      const name = patch.fullName?.trim();
      if (name && name !== me.fullName) {
        api<ApiUser>("/users/me", { method: "PATCH", json: { fullName: name } })
          .then(setMe)
          .catch((e) => toast.error(errorText(e)));
      }
    },
    [sessionUserId, me, lang],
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
    async (slotId: string): Promise<boolean> => {
      if (!uid) return false;
      try {
        await api<ApiBooking>("/bookings", {
          method: "POST",
          headers: { "Idempotency-Key": newId() },
          json: { classId: Number(slotId) },
        });
        await loadSchedule();
        return true;
      } catch (e) {
        toast.error(errorText(e));
        return false;
      }
    },
    [uid, loadSchedule],
  );

  const cancelBooking = useCallback(
    async (id: string) => {
      if (!uid) return;
      try {
        await api<ApiBooking>(`/bookings/${id}/cancel`, { method: "POST" });
        await loadSchedule();
      } catch (e) {
        toast.error(errorText(e));
      }
    },
    [uid, loadSchedule],
  );

  // Real flow: the client gets a one-time QR token (POST /access/qr-token, role CLIENT) and
  // reception scans it (POST /access/check-in, role STAFF). The demo button does both steps;
  // the scan step only succeeds when the backend lets this account act as a scanner.
  const issueQrToken = useCallback(async (): Promise<string | null> => {
    try {
      const qr = await api<{ token: string }>("/access/qr-token", { method: "POST" });
      return qr.token;
    } catch (e) {
      toast.error(errorText(e));
      return null;
    }
  }, []);

  const confirmBooking = useCallback(
    async (id: string, token: string): Promise<boolean> => {
      if (!uid) return false;
      try {
        const result = await api<CheckInResult>("/access/check-in", {
          method: "POST",
          json: { token, gate: "web-demo" },
        });
        if (result.decision !== "GRANTED") {
          toast.error(result.reason ?? "DENIED");
          return false;
        }
        await loadSchedule();
        awardEvent(`qr_confirmed_${id}`, 50, { kind: "qr", finishedAt: Date.now() });
        return true;
      } catch (e) {
        if (e instanceof ApiError && e.status === 403) {
          toast.info("Этот QR сканирует ресепшен (роль STAFF, staff@gym.kz). Покажите код на входе.");
        } else {
          toast.error(errorText(e));
        }
        return false;
      }
    },
    [uid, loadSchedule, awardEvent],
  );

  const notInApi = () => toast.info("Пока нет в API бэкенда");

  const adminSetBookingStatus = useCallback((_bookingId: string, _status: BookingStatus) => notInApi(), []);

  const adminSetUserRole = useCallback((userId: string, role: Role) => {
    const apiRole: ApiRole = role === "Admin" ? "ADMIN" : "CLIENT";
    api<ApiUser>(`/users/${userId}/role`, { method: "PATCH", json: { role: apiRole } })
      .then((u) => setUsers((prev) => prev.map((x) => (x.id === userId ? toStoredUser(u) : x))))
      .catch((e) => toast.error(errorText(e)));
  }, []);

  const adminSetUserMembership = useCallback((_userId: string, _membership: "Active" | "Expired") => notInApi(), []);
  const adminAddUser = useCallback((_u: Omit<StoredUser, "id" | "profile">) => notInApi(), []);
  const adminDeleteUser = useCallback((_userId: string) => notInApi(), []);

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
        id: `w_${newId()}`,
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
    loading,
    membershipInfo,
    buyMembership,
    apiRole: me?.role ?? null,
    issueQrToken,
    authReady,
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
