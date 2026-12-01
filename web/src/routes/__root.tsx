import { HeadContent, Outlet, createRootRoute } from "@tanstack/react-router";
import { Toaster } from "sonner";
import { AppProvider } from "@/lib/app-store";

export const Route = createRootRoute({
  component: () => (
    <AppProvider>
      <HeadContent />
      <Outlet />
      <Toaster richColors position="top-center" />
    </AppProvider>
  ),
});
