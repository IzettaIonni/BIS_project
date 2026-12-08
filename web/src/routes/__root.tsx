import { HeadContent, Outlet, createRootRoute, useRouterState } from "@tanstack/react-router";
import { Toaster } from "sonner";
import { AppShell } from "@/components/AppShell";
import { AppProvider } from "@/lib/app-store";

function Layout() {
  const path = useRouterState({ select: (r) => r.location.pathname });
  return path === "/login" ? (
    <Outlet />
  ) : (
    <AppShell>
      <Outlet />
    </AppShell>
  );
}

export const Route = createRootRoute({
  component: () => (
    <AppProvider>
      <HeadContent />
      <Layout />
      <Toaster richColors position="top-center" theme="dark" />
    </AppProvider>
  ),
});
