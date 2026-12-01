import { cloneElement, forwardRef, isValidElement, type ButtonHTMLAttributes, type ReactElement } from "react";
import { cn } from "@/lib/utils";

const variants = {
  default: "bg-gradient-primary text-primary-foreground hover:opacity-90",
  secondary: "bg-secondary text-foreground hover:bg-accent",
  ghost: "bg-transparent hover:bg-accent",
  success: "bg-success text-white hover:opacity-90",
  chip: "rounded-full border border-border bg-muted text-xs hover:bg-accent",
  destructive: "bg-destructive text-white hover:opacity-90",
  outline: "border border-border bg-transparent hover:bg-accent",
} as const;
const sizes = { default: "h-10 px-4", sm: "h-8 px-3 text-xs", lg: "h-12 px-6 text-base", icon: "h-9 w-9" } as const;

export type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: keyof typeof variants;
  size?: keyof typeof sizes;
  asChild?: boolean;
};

export const Button = forwardRef<HTMLButtonElement, ButtonProps>(
  ({ className, variant = "default", size = "default", asChild, children, ...props }, ref) => {
    const cls = cn(
      "inline-flex items-center justify-center gap-2 rounded-md text-sm font-medium transition disabled:pointer-events-none disabled:opacity-50",
      variants[variant],
      sizes[size],
      className,
    );
    if (asChild && isValidElement(children)) {
      const child = children as ReactElement<{ className?: string }>;
      return cloneElement(child, { className: cn(cls, child.props.className) });
    }
    return (
      <button ref={ref} className={cls} {...props}>
        {children}
      </button>
    );
  },
);
Button.displayName = "Button";
