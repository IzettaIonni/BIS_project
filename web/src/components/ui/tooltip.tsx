import { type ReactNode } from "react";

// Minimal stand-in: the trigger renders as-is, content shows on hover.
export const TooltipProvider = ({ children }: { children: ReactNode; delayDuration?: number }) => <>{children}</>;
export const Tooltip = ({ children }: { children: ReactNode }) => <span className="group relative inline-flex">{children}</span>;
export const TooltipTrigger = ({ children }: { children: ReactNode; asChild?: boolean }) => <>{children}</>;
export const TooltipContent = ({ children }: { children: ReactNode; side?: string; className?: string }) => (
  <span className="pointer-events-none absolute bottom-full left-1/2 z-50 mb-2 hidden -translate-x-1/2 whitespace-nowrap rounded bg-popover px-2 py-1 text-xs group-hover:block">
    {children}
  </span>
);
