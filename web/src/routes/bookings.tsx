import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { Copy, QrCode } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { PageTitle } from "@/components/AppShell";
import { fmtTime, H, qrState, useApp, type BookingStatus } from "@/lib/app-store";
import { pageHead } from "@/lib/head";
import { locales } from "@/lib/localization";
import { cn, copyText } from "@/lib/utils";

export const Route = createFileRoute("/bookings")({
  head: pageHead("My bookings", "Manage bookings and check in by QR within 1 hour of start."),
  component: Bookings,
});

const statusCls: Record<BookingStatus, string> = {
  booked: "bg-accent text-accent-foreground",
  confirmed: "bg-success text-background",
  cancelled: "bg-muted text-muted-foreground",
  missed: "bg-destructive/20 text-destructive",
};

const cd = (ms: number, tr: (s: string) => string) => {
  const m = Math.max(0, Math.floor(ms / 60000));
  return `${Math.floor(m / 60)} ${tr("h")} ${m % 60} ${tr("m")}`;
};

function FakeQr({ seed }: { seed: string }) {
  const cells = Array.from({ length: 21 * 21 }, (_, i) => ((i * 2654435761 + seed.charCodeAt(i % seed.length) * 97) >>> 7) % 3 === 0);
  return (
    <div className="grid grid-cols-[repeat(21,1fr)] gap-0 rounded-lg bg-foreground p-3">
      {cells.map((c, i) => (
        <div key={i} className={cn("aspect-square", c ? "bg-background" : "bg-foreground")} />
      ))}
    </div>
  );
}

function Bookings() {
  const { t, tr, lang, bookings, slots, cancelBooking, issueQrToken, loading } = useApp();
  const [now, setNow] = useState(() => Date.now());
  const [qr, setQr] = useState<string | null>(null);
  const [qrToken, setQrToken] = useState<string | null>(null);

  // A fresh single-use token from the backend each time the dialog opens (TTL 5 min).
  useEffect(() => {
    setQrToken(null);
    if (!qr) return;
    let alive = true;
    issueQrToken().then((tok) => {
      if (!alive) return;
      if (tok) setQrToken(tok);
      else setQr(null);
    });
    return () => {
      alive = false;
    };
  }, [qr, issueQrToken]);

  useEffect(() => {
    const i = setInterval(() => setNow(Date.now()), 15000);
    return () => clearInterval(i);
  }, []);

  const rows = bookings
    .flatMap((b) => {
      const s = slots.find((x) => x.id === b.slotId);
      return s ? [{ b, s }] : [];
    })
    // upcoming first (soonest on top), then past (most recent on top)
    .sort((a, z) => {
      const af = a.s.start >= now, zf = z.s.start >= now;
      if (af !== zf) return af ? -1 : 1;
      return af ? a.s.start - z.s.start : z.s.start - a.s.start;
    });

  return (
    <>
      <PageTitle title={t("bookings")} sub={tr("QR check-in opens exactly 1 hour before start and closes at start.")} />
      {/* The gym entry itself does not need a booking: an entry QR is available at any time. */}
      <div className="mb-4 flex justify-end">
        <Button variant="secondary" onClick={() => setQr("entry")}>
          <QrCode />
          {tr("QR for gym entry")}
        </Button>
      </div>
      <div className="space-y-3">
        {loading && rows.length === 0 && (
          <div className="space-y-3">
            {[0, 1, 2].map((i) => (
              <div key={i} className="h-20 animate-pulse rounded-xl bg-muted" />
            ))}
          </div>
        )}
        {!loading && rows.length === 0 && (
          <div className="rounded-xl border border-dashed border-border p-8 text-center text-sm text-muted-foreground">
            {tr("No bookings yet — pick a class in the schedule.")}
          </div>
        )}
        {rows.map(({ b, s }) => {
          const st: BookingStatus = b.status === "booked" && qrState(s.start, now) === "closed" ? "missed" : b.status;
          const q = qrState(s.start, now);
          return (
            <div key={b.id} className="panel flex flex-wrap items-center gap-4 p-5">
              <div className="font-display text-2xl">{fmtTime(s.start)}</div>
              <div className="flex-1">
                <div className="font-semibold">{tr(s.title)}</div>
                <div className="text-sm text-muted-foreground">
                  {tr(s.hall)} · {new Date(s.start).toLocaleDateString(locales[lang])}
                </div>
              </div>
              <span className={cn("rounded-full px-3 py-1 font-display text-[10px] uppercase", statusCls[st])}>{t(st)}</span>
              {st === "booked" && (
                <>
                  <Button
                    variant="secondary"
                    onClick={() => {
                      cancelBooking(b.id);
                      toast(tr("Booking cancelled"));
                    }}
                  >
                    {t("cancel")}
                  </Button>
                  {q === "too_early" && (
                    <Button disabled variant="secondary">
                      <QrCode />
                      {t("qrSoon")} · {cd(s.start - H - now, tr)}
                    </Button>
                  )}
                  {q === "open" && (
                    <Button className="animate-pulse" onClick={() => setQr(b.id)}>
                      <QrCode />
                      {t("qrConfirm")}
                    </Button>
                  )}
                </>
              )}
            </div>
          );
        })}
      </div>
      <Dialog open={!!qr} onOpenChange={(o) => !o && setQr(null)}>
        <DialogContent className="max-w-sm">
          <DialogHeader>
            <DialogTitle className="font-display uppercase">{tr("QR Check-in")}</DialogTitle>
          </DialogHeader>
          {qrToken ? <FakeQr seed={qrToken} /> : <div className="aspect-square animate-pulse rounded-lg bg-muted" />}
          <p className="text-center text-xs text-muted-foreground">
            {tr("Single-use code · show at reception")} · {tr("5 min")}
          </p>
          {qrToken && (
            <div className="rounded-lg bg-muted p-2 font-mono text-[10px] leading-snug break-all text-muted-foreground select-all">
              {qrToken}
            </div>
          )}
          <Button
            variant="success"
            disabled={!qrToken}
            onClick={async () => {
              if (!qrToken) return;
              if (await copyText(qrToken)) toast.success(tr("Code copied — paste it in the reception scanner"));
            }}
          >
            <Copy />
            {tr("Copy code for reception")}
          </Button>
        </DialogContent>
      </Dialog>
    </>
  );
}
