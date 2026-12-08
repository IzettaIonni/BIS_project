import { Lock } from "lucide-react";
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from "@/components/ui/tooltip";
import { useApp } from "@/lib/app-store";
import { BADGES } from "@/lib/mock";
import { cn } from "@/lib/utils";

export function XpCard({ className }: { className?: string }) {
  const { xp, level, tr } = useApp();
  const cur = xp % 500;
  return (
    <div className={cn("panel relative overflow-hidden p-6", className)}>
      <div className="absolute -right-10 -top-10 size-48 rounded-full bg-primary/20 blur-3xl" />
      <div className="font-display text-xs uppercase text-primary">
        {tr("Level")} {level}
      </div>
      <div className="mt-1 font-display text-3xl">
        {cur} / 500 {tr("XP")}
      </div>
      <div className="mt-4 h-3 overflow-hidden rounded-full bg-muted">
        <div className="h-full bg-gradient-primary shadow-glow transition-all" style={{ width: `${(cur / 500) * 100}%` }} />
      </div>
      <div className="mt-2 text-xs text-muted-foreground">
        {500 - cur} {tr("XP to Level")} {level + 1}
      </div>
    </div>
  );
}

export function BadgeShowcase() {
  const { tr, unlockedBadgeIds } = useApp();
  return (
    <TooltipProvider>
      <div className="panel p-6">
        <h2 className="mb-4 text-lg">{tr("Badges")}</h2>
        <div className="grid grid-cols-3 gap-3 sm:grid-cols-6">
          {BADGES.map((b) => {
            const unlocked = unlockedBadgeIds.includes(b.id);
            return (
              <Tooltip key={b.id}>
                <TooltipTrigger asChild>
                  <div
                    className={cn(
                      "flex aspect-square flex-col items-center justify-center rounded-xl border p-2 text-center",
                      unlocked ? "border-primary bg-accent shadow-glow" : "border-border bg-muted opacity-50 grayscale",
                    )}
                  >
                    <div className="grid size-10 place-items-center rounded-full bg-gradient-primary font-display">
                      {unlocked ? tr(b.name)[0] : <Lock className="size-4" />}
                    </div>
                    <div className="mt-2 text-[11px] font-semibold">{tr(b.name)}</div>
                  </div>
                </TooltipTrigger>
                <TooltipContent>{unlocked ? tr("Unlocked") : `${tr("Unlock:")} ${tr(b.desc)}`}</TooltipContent>
              </Tooltip>
            );
          })}
        </div>
      </div>
    </TooltipProvider>
  );
}
