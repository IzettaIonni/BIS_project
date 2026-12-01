// Thin client for the backend contract (src/main/resources/static/gym-booking-api.yaml).
// Vite proxies /api to http://localhost:8080 in dev.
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

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string) {
    super(message);
  }
}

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
    try {
      const p = await res.json();
      code = p.code ?? code;
      message = p.detail ?? p.title ?? message;
    } catch {
      // non-JSON error body
    }
    throw new ApiError(res.status, code, message);
  }
  if (res.status === 204) return undefined as T;
  const text = await res.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

export const errorText = (e: unknown) =>
  e instanceof ApiError ? `${e.code}: ${e.message}` : e instanceof Error ? e.message : String(e);
