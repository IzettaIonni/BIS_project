import { type ReactNode } from "react";
import { cn } from "@/lib/utils";

type Div = { className?: string; children?: ReactNode };

export function Dialog({ open, onOpenChange, children }: { open: boolean; onOpenChange?: (o: boolean) => void; children: ReactNode }) {
  if (!open) return null;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4" onClick={() => onOpenChange?.(false)}>
      <div onClick={(e) => e.stopPropagation()}>{children}</div>
    </div>
  );
}
export const DialogContent = ({ className, children }: Div) => (
  <div className={cn("grid w-[90vw] max-w-lg gap-4 rounded-xl border border-border bg-card p-6", className)}>{children}</div>
);
export const DialogHeader = ({ className, children }: Div) => <div className={cn("grid gap-1", className)}>{children}</div>;
export const DialogFooter = ({ className, children }: Div) => <div className={cn("flex justify-end gap-2", className)}>{children}</div>;
export const DialogTitle = ({ className, children }: Div) => <h2 className={cn("text-lg font-semibold", className)}>{children}</h2>;
export const DialogDescription = ({ className, children }: Div) => <p className={cn("text-sm text-muted-foreground", className)}>{children}</p>;
