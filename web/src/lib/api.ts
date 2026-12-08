// Thin client for the backend contract (src/main/resources/static/gym-booking-api.yaml).
// Vite proxies /api to http://localhost:8080 in dev.
import { translate, type Language } from "@/lib/localization";
const BASE = "/api/v1";
const TOKENS_KEY = "musclespro_tokens_v2";

export type ApiRole = "CLIENT" | "TRAINER" | "STAFF" | "ADMIN";
export type ApiUser = { id: number; email: string; fullName: string; phone?: string; role: ApiRole; createdAt: string };
export type TokenPair = { accessToken: string; refreshToken: string; expiresIn: number; user: ApiUser };
export type ApiClass = {
  id: number;
  name: string;
  type: string;
  trainer?: { id: number; fullName: string };
  startTime: string;
  durationMin: number;
  room: string;
  capacity: number;
  bookedCount: number;
  status: "SCHEDULED" | "CANCELLED" | "FINISHED";
};
export type ApiBooking = {
  id: number;
  clientId: number;
  class: ApiClass;
  status: "BOOKED" | "CANCELLED" | "ATTENDED" | "NO_SHOW";
  bookedAt: string;
  checkedInAt?: string | null;
};
export type ApiMembership = {
  id: number;
  status: "ACTIVE" | "EXPIRED" | "FROZEN";
  visitsLeft: number | null;
  endDate: string;
  plan?: { name: string };
};
export type ApiMetric = { type: "HEART_RATE" | "STEPS" | "CALORIES"; value: number; unit?: string; recordedAt: string };
export type Page<T> = { items: T[]; total: number };
export type ApiAssistantMessage = { id: number; role: "USER" | "ASSISTANT"; text: string; source?: "LLM" | "FALLBACK"; createdAt: string };
export type CheckInResult = { decision: "GRANTED" | "DENIED"; reason?: string };

export type ApiExercise = {
  id: number;
  name: string;
  description?: string;
  muscleGroups: { id: number; name: string; role: "PRIMARY" | "SECONDARY" }[];
};
export type ApiMuscleGroup = { id: number; name: string; description?: string };
export type ApiVisit = { id: number; userId: number; gate: string; checkedInAt: string; bookingId: number | null };
export type ApiTrainer = { id: number; userId: number; fullName: string; specializations: string[] };
export type ApiCheckIn = {
  decision: "GRANTED" | "DENIED";
  reason?: "TOKEN_INVALID" | "TOKEN_EXPIRED" | "TOKEN_ALREADY_USED" | "NO_ACTIVE_MEMBERSHIP" | "NO_VISITS_LEFT" | null;
  user?: { id: number; fullName: string } | null;
  membership?: ApiMembership | null;
  booking?: ApiBooking | null;
  visitId?: number | null;
};
export type ApiPlan = { id: number; name: string; durationDays: number; visitLimit: number | null; price: number };
export type FieldError = { field: string; message: string };

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string, public fields: FieldError[] = []) {
    super(message);
  }
}

// Error toasts are built outside React, so the store keeps this in sync with the UI language.
let uiLang: Language = "EN";
export const setErrorLanguage = (lang: Language) => {
  uiLang = lang;
};

type Tokens = { accessToken: string; refreshToken: string };
let tokens: Tokens | null = load();

function load(): Tokens | null {
  try {
    const raw = localStorage.getItem(TOKENS_KEY);
    return raw ? (JSON.parse(raw) as Tokens) : null;
  } catch {
    return null;
  }
}

export function setTokens(t: Tokens | null) {
  tokens = t;
  try {
    if (t) localStorage.setItem(TOKENS_KEY, JSON.stringify(t));
    else localStorage.removeItem(TOKENS_KEY);
  } catch {
    // storage unavailable: session lives in memory only
  }
}

export const hasSession = () => tokens !== null;

// One refresh at a time: a refresh token is single-use, so two parallel refreshes
// (e.g. React StrictMode double effects) would make the backend revoke the session.
let refreshing: Promise<boolean> | null = null;
function refresh(): Promise<boolean> {
  if (!refreshing) refreshing = doRefresh().finally(() => (refreshing = null));
  return refreshing;
}

async function doRefresh(): Promise<boolean> {
  if (!tokens) return false;
  const res = await fetch(`${BASE}/auth/refresh`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ refreshToken: tokens.refreshToken }),
  });
  if (!res.ok) {
    setTokens(null);
    return false;
  }
  const pair = (await res.json()) as TokenPair;
  setTokens({ accessToken: pair.accessToken, refreshToken: pair.refreshToken });
  return true;
}

export async function api<T>(path: string, init: RequestInit & { json?: unknown } = {}, retried = false): Promise<T> {
  const headers = new Headers(init.headers);
  if (init.json !== undefined) headers.set("Content-Type", "application/json");
  if (tokens) headers.set("Authorization", `Bearer ${tokens.accessToken}`);
  const res = await fetch(`${BASE}${path}`, {
    ...init,
    headers,
    body: init.json !== undefined ? JSON.stringify(init.json) : init.body,
  });
  if (res.status === 401 && tokens && !retried && !path.startsWith("/auth/")) {
    if (await refresh()) return api<T>(path, init, true);
  }
  if (!res.ok) {
    let code = "ERROR";
    let message = res.statusText;
    let fields: FieldError[] = [];
    try {
      const p = await res.json();
      code = p.code ?? code;
      message = p.detail ?? p.title ?? message;
      if (Array.isArray(p.errors)) fields = p.errors;
    } catch {
      // non-JSON error body
    }
    throw new ApiError(res.status, code, message, fields);
  }
  if (res.status === 204) return undefined as T;
  const text = await res.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

// Plain-language texts for the codes a user can actually run into; the rest show the server's message.
const codeText: Record<string, string> = {
  NO_ACTIVE_MEMBERSHIP: "You need an active membership to book. Get one in Profile.",
  CLASS_FULL: "This class is full.",
  CLASS_NOT_BOOKABLE: "This class has already started or was cancelled.",
  ALREADY_BOOKED: "You are already booked for this class.",
  EMAIL_TAKEN: "Email already exists",
  RATE_LIMITED: "Too many questions, try again later",
  CANCEL_DEADLINE_PASSED: "It is too late to cancel this booking.",
  SCHEDULE_CONFLICT: "You already have a class at this time.",
  MEMBERSHIP_OVERLAP: "You already have a membership for these dates.",
  ALREADY_EXISTS: "An exercise with this name already exists.",
};

const fieldText: Record<string, string> = {
  password: "Password must be 8 to 72 characters.",
  email: "Enter a valid email address.",
  fullName: "Full name is required (up to 100 characters).",
  text: "Message must be 1 to 1000 characters.",
  name: "Name is required (up to 150 characters).",
  muscleGroups: "Choose at least one primary muscle group.",
};

export function errorText(e: unknown): string {
  if (!(e instanceof ApiError)) return e instanceof Error ? e.message : String(e);
  if (e.fields.length > 0) {
    return e.fields
      .map((f) => (fieldText[f.field] ? translate(fieldText[f.field], uiLang) : `${f.field}: ${f.message}`))
      .filter((t, i, all) => all.indexOf(t) === i)
      .join(" ");
  }
  const known = codeText[e.code];
  return known ? translate(known, uiLang) : e.message;
}
