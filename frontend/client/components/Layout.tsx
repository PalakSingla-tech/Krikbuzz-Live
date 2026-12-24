import { LogOut } from "lucide-react";
import { Link, Outlet } from "react-router-dom";
import { useAuthActions } from "@/lib/auth";

export function Layout() {
  const { user, logout } = useAuthActions();
  return (
    <div className="flex min-h-screen flex-col">
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:absolute focus:left-3 focus:top-3 focus:z-50 focus:rounded-full focus:bg-accent focus:px-4 focus:py-2"
      >
        Skip to content
      </a>
      <header className="bg-ink text-white">
        <div className="mx-auto flex h-16 w-full max-w-6xl items-center justify-between gap-3 px-4">
          <Link
            to="/"
            className="flex items-center gap-2.5 font-display text-xl font-extrabold tracking-tight"
          >
            <img src="/icon.svg" alt="" className="h-9 w-9 rounded-xl ring-1 ring-white/15" />
            <span>
              krik<span className="text-accent">buzz</span>
              <span className="ml-1.5 rounded-full bg-destructive px-2 py-0.5 align-middle font-sans text-[10px] font-bold uppercase tracking-widest">
                Live
              </span>
            </span>
          </Link>
          {user ? (
            <div className="flex min-w-0 items-center gap-2">
              <span className="truncate text-sm font-medium">{user.name}</span>
              {user.role === "ADMIN" && (
                <span className="rounded-full bg-accent px-2 py-0.5 text-xs font-bold text-accent-foreground">
                  Admin
                </span>
              )}
              <button
                onClick={logout}
                aria-label="Log out"
                className="rounded-full p-2 hover:bg-white/10"
              >
                <LogOut className="h-4 w-4" />
              </button>
            </div>
          ) : (
            <Link
              to="/login"
              className="rounded-full bg-accent px-4 py-2 text-sm font-bold text-accent-foreground transition hover:brightness-105"
            >
              Log in
            </Link>
          )}
        </div>
      </header>
      <main id="main" className="flex-1">
        <Outlet />
      </main>
      <footer className="px-4 pb-28 pt-8 text-center text-xs text-muted-foreground lg:pb-8">
        Krikbuzz Live · Real-time match centre powered by Spring Boot, WebSockets, PostgreSQL & Redis.
      </footer>
    </div>
  );
}
