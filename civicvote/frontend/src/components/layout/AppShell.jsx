import { useEffect, useState } from "react";
import { NavLink, Outlet, useLocation, useNavigate } from "react-router-dom";
import { AnimatePresence, motion } from "framer-motion";
import {
  Activity, BarChart3, ClipboardCheck, FileCheck2, Gauge, LayoutDashboard, LogOut, Menu, Moon, Receipt,
  ShieldCheck, Sun, TimerReset, User, Users, Vote, X,
} from "lucide-react";
import clsx from "clsx";
import { useAuth } from "../../lib/auth";
import { useTheme } from "../../lib/theme";
import { getSession, jwtPayload } from "../../lib/api";
import { mmss, secondsLeft } from "../../lib/format";
import { Badge, Logo } from "../ui";
import DevPanel from "./DevPanel";

const NAV = [
  { group: "Overview", items: [["/app", "Dashboard", LayoutDashboard, true]] },
  { group: "Elections", items: [["/app/elections", "Elections", Vote], ["/app/results", "Results", BarChart3], ["/app/receipts", "My receipts", Receipt]] },
  { group: "Administration", admin: true, items: [["/app/admin/users", "Users", Users], ["/app/admin/audit", "Audit ledger", FileCheck2], ["/app/admin/system", "System health", Gauge], ["/app/admin/checks", "Live checks", ClipboardCheck]] },
];

function Sidebar({ onNavigate }) {
  const { isAdmin } = useAuth();
  return (
    <div className="flex h-full flex-col bg-ink-950 px-4 py-5 text-slate-300">
      <div className="px-2"><Logo light /></div>
      <nav className="mt-8 flex-1 space-y-7 overflow-y-auto">
        {NAV.filter((g) => !g.admin || isAdmin).map((g) => (
          <div key={g.group}>
            <p className="mb-2 px-3 text-[10px] font-bold uppercase tracking-[0.2em] text-slate-500">{g.group}</p>
            <div className="space-y-1">
              {g.items.map(([to, label, Icon, end]) => (
                <NavLink key={to} to={to} end={end} onClick={onNavigate} className="relative block">
                  {({ isActive }) => (
                    <div className={clsx("relative flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition", isActive ? "text-white" : "hover:bg-white/5 hover:text-white")}>
                      {isActive && <motion.span layoutId="nav-active" className="absolute inset-0 rounded-xl bg-gradient-to-r from-brand-600/90 to-indigo-500/70 shadow-glow" transition={{ type: "spring", stiffness: 380, damping: 32 }} />}
                      <Icon className="relative h-4 w-4" /><span className="relative">{label}</span>
                    </div>
                  )}
                </NavLink>
              ))}
            </div>
          </div>
        ))}
      </nav>
      <div className="mt-6 rounded-xl border border-white/10 bg-white/5 p-3 text-xs">
        <p className="flex items-center gap-1.5 font-semibold text-white"><ShieldCheck className="h-3.5 w-3.5 text-emerald-400" /> Secured session</p>
        <p className="mt-1 text-slate-400">JWT · auto-refresh · gateway :8080</p>
      </div>
    </div>
  );
}

function TokenChip() {
  const [left, setLeft] = useState(0);
  useEffect(() => {
    const tick = () => setLeft(secondsLeft(jwtPayload(getSession()?.token || "").exp || 0));
    tick();
    const t = setInterval(tick, 1000);
    return () => clearInterval(t);
  }, []);
  return (
    <span title="Access token lifetime — renewed automatically with the refresh token"
      className={clsx("hidden items-center gap-1.5 rounded-lg px-2.5 py-1 font-mono text-xs sm:flex", left < 60 ? "bg-amber-50 text-amber-700 dark:bg-amber-500/10 dark:text-amber-300" : "bg-slate-100 text-slate-600 dark:bg-white/5 dark:text-slate-300")}>
      <TimerReset className="h-3.5 w-3.5" /> {left > 0 ? mmss(left) : "refreshing…"}
    </span>
  );
}

function UserMenu() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  return (
    <div className="relative">
      <button onClick={() => setOpen((o) => !o)} className="flex items-center gap-2.5 rounded-xl py-1 pl-1 pr-2 transition hover:bg-slate-100 dark:hover:bg-white/5">
        <span className="grid h-8 w-8 place-items-center rounded-lg bg-gradient-to-br from-brand-500 to-emerald-500 text-sm font-bold uppercase text-white">{user?.username?.[0]}</span>
        <span className="hidden text-left text-sm leading-tight sm:block"><span className="block font-semibold">{user?.username}</span><span className="text-xs text-slate-500">{user?.role}</span></span>
      </button>
      <AnimatePresence>
        {open && (
          <>
            <div className="fixed inset-0 z-30" onClick={() => setOpen(false)} />
            <motion.div initial={{ opacity: 0, y: -8, scale: 0.96 }} animate={{ opacity: 1, y: 0, scale: 1 }} exit={{ opacity: 0, y: -8, scale: 0.96 }}
              className="card absolute right-0 z-40 mt-2 w-56 p-1.5">
              <div className="px-3 py-2 text-xs text-slate-500">{user?.email}</div>
              <button onClick={() => { setOpen(false); navigate("/app/profile"); }} className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-sm hover:bg-slate-100 dark:hover:bg-white/5"><User className="h-4 w-4" /> Profile & security</button>
              <button onClick={() => { logout(); navigate("/"); }} className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-sm text-rose-600 hover:bg-rose-50 dark:hover:bg-rose-500/10"><LogOut className="h-4 w-4" /> Sign out</button>
            </motion.div>
          </>
        )}
      </AnimatePresence>
    </div>
  );
}

export default function AppShell() {
  const { isAdmin } = useAuth();
  const { theme, toggle } = useTheme();
  const location = useLocation();
  const [mobile, setMobile] = useState(false);
  return (
    <div className="min-h-screen lg:grid lg:grid-cols-[260px_1fr]">
      <aside className="sticky top-0 hidden h-screen lg:block"><Sidebar /></aside>
      <AnimatePresence>
        {mobile && (
          <motion.div className="fixed inset-0 z-50 lg:hidden" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
            <div className="absolute inset-0 bg-ink-950/60" onClick={() => setMobile(false)} />
            <motion.div initial={{ x: -280 }} animate={{ x: 0 }} exit={{ x: -280 }} transition={{ type: "spring", damping: 28, stiffness: 280 }} className="absolute inset-y-0 left-0 w-[260px]">
              <Sidebar onNavigate={() => setMobile(false)} />
              <button onClick={() => setMobile(false)} className="absolute right-3 top-5 text-slate-400"><X /></button>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
      <div className="flex min-w-0 flex-col">
        <header className="sticky top-0 z-20 flex items-center justify-between gap-3 border-b border-slate-200/80 bg-white/75 px-4 py-3 backdrop-blur-xl dark:border-white/10 dark:bg-ink-950/75 sm:px-8">
          <div className="flex items-center gap-3">
            <button className="rounded-lg p-2 hover:bg-slate-100 lg:hidden dark:hover:bg-white/5" onClick={() => setMobile(true)} aria-label="Open menu"><Menu className="h-5 w-5" /></button>
            <Badge tone={isAdmin ? "brand" : "green"}>{isAdmin ? "Administrator" : "Voter"}</Badge>
          </div>
          <div className="flex items-center gap-2">
            <TokenChip />
            <button onClick={toggle} className="rounded-lg p-2 text-slate-500 transition hover:bg-slate-100 hover:text-slate-900 dark:hover:bg-white/5 dark:hover:text-white" aria-label="Toggle theme">
              <AnimatePresence mode="wait">
                <motion.span key={theme} initial={{ rotate: -90, opacity: 0 }} animate={{ rotate: 0, opacity: 1 }} exit={{ rotate: 90, opacity: 0 }} className="block">
                  {theme === "dark" ? <Sun className="h-5 w-5" /> : <Moon className="h-5 w-5" />}
                </motion.span>
              </AnimatePresence>
            </button>
            <UserMenu />
          </div>
        </header>
        <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-8 sm:px-8">
          <AnimatePresence mode="wait">
            <motion.div key={location.pathname} initial={{ opacity: 0, y: 14 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -10 }} transition={{ duration: 0.25, ease: [0.16, 1, 0.3, 1] }}>
              <Outlet />
            </motion.div>
          </AnimatePresence>
        </main>
      </div>
      <DevPanel />
    </div>
  );
}

