import { forwardRef, type TextareaHTMLAttributes } from "react";
import { cn } from "@/lib/utils";

export const Textarea = forwardRef<HTMLTextAreaElement, TextareaHTMLAttributes<HTMLTextAreaElement>>(({ className, ...props }, ref) => (
  <textarea
    ref={ref}
    className={cn("min-h-20 w-full rounded-md border border-input bg-background p-3 text-sm outline-none focus:border-primary", className)}
    {...props}
  />
));
Textarea.displayName = "Textarea";
