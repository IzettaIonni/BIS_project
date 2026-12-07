import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { LangSwitch } from "@/components/AppShell";
import { useApp, type Lang } from "@/lib/app-store";
import { pageHead } from "@/lib/head";
import { cn } from "@/lib/utils";

export const Route = createFileRoute("/login")({
  head: pageHead("Sign in", "Sign in or create your MusclesPRO gym account."),
  component: Login,
});

function Login() {
  const { t, tr, login, register, setLang, lang } = useApp();
  const nav = useNavigate();
  const [tab, setTab] = useState<"in" | "up">("in");
  const [email, setEmail] = useState("");
  const [pw, setPw] = useState("");
  const [name, setName] = useState("");
  const [errMsg, setErrMsg] = useState<string | null>(null);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrMsg(null);
    if (!email.includes("@") || pw.length < 4) {
      setErrMsg("Invalid email or password");
      return;
    }

    if (tab === "in") {
      const res = await login(email, pw);
      if (!res.ok) {
        setErrMsg(res.errorKey);
        return;
      }
      nav({ to: "/" });
      return;
    }

    if (!name.trim()) {
      setErrMsg("Full name is required");
      return;
    }
    const res = await register(name, email, pw, lang);
    if (!res.ok) {
      setErrMsg(res.errorKey);
      return;
    }
    nav({ to: "/" });
  };

  return (
    <div className="grid min-h-screen md:grid-cols-2">
      <div className="relative hidden flex-col justify-between bg-gradient-sidebar p-10 md:flex">
        <div className="font-display text-2xl">
          Muscles<span className="opacity-70">PRO</span>
        </div>
        <div>
          <h1 className={cn("whitespace-pre-line break-words text-3xl leading-tight lg:text-4xl")}>{t("loginHeadline")}</h1>
          <p className="mt-6 max-w-sm opacity-80">{t("loginDescription")}</p>
        </div>
        <div className="text-xs opacity-70">{t("loginAdminTip")}</div>
      </div>
      <div className="flex flex-col p-6">
        <div className="flex items-center justify-between">
          <div className="font-display md:invisible">MusclesPRO</div>
          <LangSwitch />
        </div>
        <form onSubmit={submit} className="m-auto w-full max-w-sm space-y-4">
          <div className="flex rounded-lg bg-muted p-1">
            {(["in", "up"] as const).map((k) => (
              <Button
                variant="ghost"
                type="button"
                key={k}
                onClick={() => {
                  setTab(k);
                  setErrMsg(null);
                }}
                className={cn("flex-1 rounded-md py-2 font-display text-xs uppercase", tab === k ? "bg-gradient-primary" : "text-muted-foreground")}
              >
                {k === "in" ? t("signIn") : t("createAccount")}
              </Button>
            ))}
          </div>
          {tab === "up" && (
            <Input
              required
              placeholder={tr("Full name")}
              value={name}
              onChange={(e) => {
                setName(e.target.value);
                setErrMsg(null);
              }}
            />
          )}
          <Input
            type="email"
            required
            placeholder={tr("Email")}
            value={email}
            onChange={(e) => {
              setEmail(e.target.value);
              setErrMsg(null);
            }}
          />
          <Input
            type="password"
            required
            placeholder={tr("Password")}
            minLength={tab === "up" ? 8 : undefined}
            maxLength={72}
            value={pw}
            onChange={(e) => {
              setPw(e.target.value);
              setErrMsg(null);
            }}
          />
          {tab === "up" && <p className="-mt-1 text-xs text-muted-foreground">{tr("Password")}: {tr("8 to 72 characters")}</p>}
          {tab === "up" && (
            <select
              value={lang}
              onChange={(e) => setLang(e.target.value as Lang)}
              className="h-9 w-full rounded-md border border-input bg-muted px-3 text-sm"
            >
              <option value="EN">English</option>
              <option value="RU">Русский</option>
              <option value="KZ">Қазақша</option>
            </select>
          )}
          {errMsg && <p className="text-sm text-destructive">{tr(errMsg)}</p>}
          <Button type="submit" className="w-full" size="lg">
            {tab === "in" ? t("signIn") : t("createAccount")}
          </Button>
        </form>
      </div>
    </div>
  );
}
