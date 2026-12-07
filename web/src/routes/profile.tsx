import { useEffect, useState } from "react";
import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { Flame } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { PageTitle } from "@/components/AppShell";
import { BadgeShowcase, XpCard } from "@/components/Gamification";
import { useApp, type FitnessGoal, type FitnessLevel, type Lang } from "@/lib/app-store";
import { pageHead } from "@/lib/head";
import { api, type ApiPlan } from "@/lib/api";
import { locales } from "@/lib/localization";

export const Route = createFileRoute("/profile")({
  head: pageHead("Profile", "Your membership, level, streak and preferences."),
  component: Profile,
});

const sel = "h-9 w-full rounded-md border border-input bg-muted px-3 text-sm disabled:opacity-60";

function Profile() {
  const { t, tr, user, userProfile, updateProfile, lang, logout, streak, level, membershipInfo, buyMembership } = useApp();
  const [plans, setPlans] = useState<ApiPlan[]>([]);
  const [buying, setBuying] = useState<number | null>(null);
  useEffect(() => {
    if (membershipInfo) return;
    api<ApiPlan[]>("/membership-plans")
      .then(setPlans)
      .catch(() => setPlans([]));
  }, [membershipInfo]);
  const nav = useNavigate();
  const [edit, setEdit] = useState(false);
  const [f, setF] = useState<{
    name: string;
    level: FitnessLevel;
    goal: FitnessGoal;
    lang: Lang;
  }>({
    name: user?.name ?? "",
    level: userProfile?.level ?? "Intermediate",
    goal: userProfile?.goal ?? "Muscle Gain",
    lang,
  });

  return (
    <>
      <PageTitle
        title={t("profile")}
        right={
          <Button
            variant="secondary"
            onClick={() => {
              logout();
              nav({ to: "/login" });
            }}
          >
            {t("logout")}
          </Button>
        }
      />
      <div className="panel mb-4 flex flex-wrap items-center gap-6 p-6">
        <div className="grid size-20 place-items-center rounded-full bg-gradient-primary font-display text-3xl shadow-glow">
          {user?.name[0]?.toUpperCase()}
        </div>
        <div className="flex-1">
          <div className="font-display text-2xl">{user?.name}</div>
          <div className="text-sm text-muted-foreground">{user?.email}</div>
          <div className="mt-2 flex flex-wrap gap-2">
            <span className="rounded-full bg-success px-3 py-0.5 text-xs font-semibold text-background">
              {tr(user?.membership ?? "Active")}
            </span>
            <span className="rounded-full bg-secondary px-3 py-0.5 text-xs">{tr(user?.role ?? "Member")}</span>
            <span className="rounded-full bg-secondary px-3 py-0.5 text-xs">
              {tr("Level")} {level}
            </span>
          </div>
        </div>
        <div className="flex items-center gap-2 font-display text-xl">
          <Flame className="text-primary" />
          {streak} {t("streak")}
        </div>
      </div>
      <div className="panel mb-4 grid gap-4 p-6 sm:grid-cols-3">
        {membershipInfo ? (
          <>
            <div>
              <div className="text-xs uppercase text-muted-foreground">{tr("Membership")}</div>
              <div className="font-display text-xl">{membershipInfo.plan}</div>
            </div>
            <div>
              <div className="text-xs uppercase text-muted-foreground">{tr("Visits left")}</div>
              <div className="font-display text-xl">{membershipInfo.visitsLeft ?? tr("Unlimited")}</div>
            </div>
            <div>
              <div className="text-xs uppercase text-muted-foreground">{tr("Valid until")}</div>
              <div className="font-display text-xl">{new Date(membershipInfo.endDate).toLocaleDateString()}</div>
            </div>
          </>
        ) : (
          <div className="sm:col-span-3">
            <div className="mb-3 text-sm text-muted-foreground">
              {tr("No active membership")} · {tr("Choose a plan to book classes and enter the gym.")}
            </div>
            <div className="grid gap-3 sm:grid-cols-3">
              {plans.map((p) => (
                <div key={p.id} className="flex flex-col gap-2 rounded-xl border border-border bg-muted/40 p-4">
                  <div className="font-display text-lg uppercase">{tr(p.name)}</div>
                  <div className="text-sm text-muted-foreground">
                    {p.durationDays} {tr("days")} · {p.visitLimit ? `${p.visitLimit} ${tr("visits")}` : tr("Unlimited")}
                  </div>
                  <div className="font-display text-2xl">{p.price.toLocaleString(locales[lang])} ₸</div>
                  <Button
                    className="mt-auto"
                    disabled={buying !== null}
                    onClick={async () => {
                      setBuying(p.id);
                      if (await buyMembership(p.id)) toast.success(tr("Membership activated"));
                      setBuying(null);
                    }}
                  >
                    {buying === p.id ? "…" : tr("Get membership")}
                  </Button>
                </div>
              ))}
            </div>
            <div className="mt-2 text-xs text-muted-foreground">{tr("Demo: no payment, the membership starts today.")}</div>
          </div>
        )}
      </div>
      <div className="grid gap-4 lg:grid-cols-2">
        <div className="panel space-y-3 p-6">
          <div className="flex items-center justify-between">
            <h2 className="text-lg">{tr("Details")}</h2>
            {!edit && (
              <Button
                size="sm"
                variant="secondary"
                onClick={() => {
                  setF({
                    name: user?.name ?? "",
                    level: userProfile?.level ?? "Intermediate",
                    goal: userProfile?.goal ?? "Muscle Gain",
                    lang,
                  });
                  setEdit(true);
                }}
              >
                {tr("Edit profile")}
              </Button>
            )}
          </div>
          <Input
            aria-label={tr("Name")}
            disabled={!edit}
            value={f.name}
            onChange={(e) => setF({ ...f, name: e.target.value })}
          />
          <select
            aria-label={tr("Level")}
            disabled={!edit}
            className={sel}
            value={f.level}
            onChange={(e) => setF({ ...f, level: e.target.value as FitnessLevel })}
          >
            {(["Beginner", "Intermediate", "Advanced"] as const).map((x) => (
              <option key={x} value={x}>
                {tr(x)}
              </option>
            ))}
          </select>
          <select
            disabled={!edit}
            className={sel}
            value={f.goal}
            onChange={(e) => setF({ ...f, goal: e.target.value as FitnessGoal })}
          >
            {(["Weight Loss", "Muscle Gain", "Endurance"] as const).map((x) => (
              <option key={x} value={x}>
                {tr(x)}
              </option>
            ))}
          </select>
          <select
            disabled={!edit}
            className={sel}
            value={f.lang}
            onChange={(e) => setF({ ...f, lang: e.target.value as Lang })}
          >
            <option value="EN">English</option>
            <option value="RU">Русский</option>
            <option value="KZ">Қазақша</option>
          </select>
          {edit && (
            <Button
              onClick={() => {
                updateProfile({
                  fullName: f.name.trim() || user?.name || "",
                  level: f.level,
                  goal: f.goal,
                  lang: f.lang,
                });
                setEdit(false);
                toast.success(tr("Saved"));
              }}
            >
              {tr("Save changes")}
            </Button>
          )}
        </div>
        <XpCard />
      </div>
      <div className="mt-4">
        <BadgeShowcase />
      </div>
    </>
  );
}
