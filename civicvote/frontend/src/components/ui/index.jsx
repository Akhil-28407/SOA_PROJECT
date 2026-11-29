import { createContext, useCallback, useContext, useEffect, useRef, useState } from "react";
import { AnimatePresence, animate, motion, useInView } from "framer-motion";
import { AlertTriangle, CheckCircle2, Info, Loader2, X, XCircle } from "lucide-react";
import clsx from "clsx";

/* ---------------------------------------------------------------- Button */
const variants = {
  primary: "bg-gradient-to-r from-brand-600 to-indigo-500 text-white shadow-glow hover:brightness-110",
  secondary: "border border-slate-200 bg-white text-slate-700 hover:bg-slate-50 dark:border-white/10 dark:bg-ink-800 dark:text-slate-200 dark:hover:bg-ink-700",
  ghost: "text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-white/5",
  danger: "border border-rose-200 bg-white text-rose-600 hover:bg-rose-50 dark:border-rose-500/30 dark:bg-transparent dark:text-rose-400 dark:hover:bg-rose-500/10",
  success: "bg-gradient-to-r from-emerald-600 to-teal-500 text-white shadow-lg shadow-emerald-600/25 hover:brightness-110",
  light: "bg-white text-ink-900 hover:bg-slate-100",
};
const sizes = { sm: "px-3 py-1.5 text-xs", md: "px-4 py-2.5 text-sm", lg: "px-6 py-3.5 text-base" };

export function Button({ variant = "primary", size = "md", loading, icon: Icon, children, className, ...props }) {
  return (
    <motion.button
      whileHover={{ y: props.disabled ? 0 : -1 }}
      whileTap={{ scale: props.disabled ? 1 : 0.97 }}
      className={clsx("relative inline-flex items-center justify-center gap-2 overflow-hidden rounded-xl font-semibold transition disabled:cursor-not-allowed disabled:opacity-50",
        variants[variant], sizes[size], className)}
      disabled={loading || props.disabled}
      {...props}
    >
      {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : Icon && <Icon className="h-4 w-4" />}
      {children}
    </motion.button>
  );
}

/* ---------------------------------------------------------------- Card */
export function Card({ className, children, hover = false, ...props }) {
  return (
    <motion.div
      whileHover={hover ? { y: -4, transition: { type: "spring", stiffness: 300, damping: 20 } } : undefined}
      className={clsx("card p-5", hover && "transition-shadow hover:shadow-xl", className)} {...props}>
      {children}
    </motion.div>
  );
}

/* ---------------------------------------------------------------- Badges */
const tones = {
  green: "bg-emerald-50 text-emerald-700 ring-emerald-600/20 dark:bg-emerald-500/10 dark:text-emerald-300",
  blue: "bg-sky-50 text-sky-700 ring-sky-600/20 dark:bg-sky-500/10 dark:text-sky-300",
  gray: "bg-slate-100 text-slate-600 ring-slate-500/20 dark:bg-white/5 dark:text-slate-300",
  red: "bg-rose-50 text-rose-700 ring-rose-600/20 dark:bg-rose-500/10 dark:text-rose-300",
  amber: "bg-amber-50 text-amber-700 ring-amber-600/20 dark:bg-amber-500/10 dark:text-amber-300",
  brand: "bg-brand-50 text-brand-700 ring-brand-600/20 dark:bg-brand-500/15 dark:text-brand-300",
};
export function Badge({ tone = "gray", pulse, children, className }) {
  return (
    <span className={clsx("inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset", tones[tone], className)}>
      {pulse && (
        <span className="relative flex h-2 w-2">
          <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-current opacity-60" />
          <span className="relative inline-flex h-2 w-2 rounded-full bg-current" />
        </span>
      )}
      {children}
    </span>
  );
}
export function StatusBadge({ status }) {
  const map = { ACTIVE: ["green", true], UPCOMING: ["blue", false], CLOSED: ["gray", false], UP: ["green", true], DOWN: ["red", false], UNREACHABLE: ["red", false] };
  const [tone, pulse] = map[status] || ["gray", false];
  return <Badge tone={tone} pulse={pulse}>{status ?? "—"}</Badge>;
}

/* ---------------------------------------------------------------- Inputs */
export function Field({ label, error, hint, children }) {
  return (
    <label className="block">
      {label && <span className="label">{label}</span>}
      {children}
      <AnimatePresence>
        {error && <motion.span initial={{ opacity: 0, y: -4 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0 }} className="mt-1 block text-xs font-medium text-rose-600 dark:text-rose-400">{error}</motion.span>}
      </AnimatePresence>
      {hint && !error && <span className="mt-1 block text-xs text-slate-500">{hint}</span>}
    </label>
  );
}

/* ---------------------------------------------------------------- Modal */
export function Modal({ open, onClose, title, children, width = "max-w-lg" }) {
  useEffect(() => {
    if (!open) return;
    const onKey = (e) => e.key === "Escape" && onClose?.();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, onClose]);
  return (
    <AnimatePresence>
      {open && (
        <motion.div className="fixed inset-0 z-50 flex items-center justify-center p-4" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
          <div className="absolute inset-0 bg-ink-950/60 backdrop-blur-sm" onClick={onClose} />
          <motion.div
            role="dialog" aria-modal="true"
            initial={{ opacity: 0, y: 24, scale: 0.96 }} animate={{ opacity: 1, y: 0, scale: 1 }} exit={{ opacity: 0, y: 16, scale: 0.97 }}
            transition={{ type: "spring", stiffness: 320, damping: 28 }}
            className={clsx("card relative w-full p-6", width)}>
            <div className="mb-4 flex items-start justify-between gap-4">
              <h3 className="text-lg font-bold">{title}</h3>
              <button onClick={onClose} className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-700 dark:hover:bg-white/5" aria-label="Close"><X className="h-5 w-5" /></button>
            </div>
            {children}
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
}

/* ---------------------------------------------------------------- Toasts */
const ToastContext = createContext(() => {});
export function ToastProvider({ children }) {
  const [items, setItems] = useState([]);
  const push = useCallback((message, tone = "info") => {
    const id = Math.random().toString(36).slice(2);
    setItems((xs) => [...xs, { id, message, tone }]);
    setTimeout(() => setItems((xs) => xs.filter((x) => x.id !== id)), tone === "error" ? 7000 : 4500);
  }, []);
  const icons = { success: CheckCircle2, error: XCircle, warning: AlertTriangle, info: Info };
  const colors = { success: "text-emerald-500", error: "text-rose-500", warning: "text-amber-500", info: "text-brand-500" };
  return (
    <ToastContext.Provider value={push}>
      {children}
      <div className="pointer-events-none fixed bottom-4 right-4 z-[60] flex w-[min(400px,calc(100vw-2rem))] flex-col gap-2">
        <AnimatePresence>
          {items.map((t) => {
            const Icon = icons[t.tone] || Info;
            return (
              <motion.div key={t.id} layout initial={{ opacity: 0, x: 60, scale: 0.95 }} animate={{ opacity: 1, x: 0, scale: 1 }} exit={{ opacity: 0, x: 60 }}
                className="card pointer-events-auto flex items-start gap-3 p-4 shadow-2xl">
                <Icon className={clsx("mt-0.5 h-5 w-5 shrink-0", colors[t.tone])} />
                <p className="text-sm">{t.message}</p>
              </motion.div>
            );
          })}
        </AnimatePresence>
      </div>
    </ToastContext.Provider>
  );
}
export const useToast = () => useContext(ToastContext);

/* ---------------------------------------------------------------- Misc */
export function AnimatedNumber({ value, suffix = "", decimals = 0, className }) {
  const ref = useRef(null);
  const inView = useInView(ref, { once: true });
  useEffect(() => {
    if (!inView || value == null) return;
    const controls = animate(0, Number(value), {
      duration: 1.2, ease: [0.16, 1, 0.3, 1],
      onUpdate: (v) => { if (ref.current) ref.current.textContent = v.toFixed(decimals) + suffix; },
    });
    return () => controls.stop();
  }, [inView, value, suffix, decimals]);
  return <span ref={ref} className={className}>0{suffix}</span>;
}

export function Skeleton({ className }) { return <div className={clsx("skeleton", className)} />; }

export function EmptyState({ icon: Icon = Info, title, text, action }) {
  return (
    <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} className="flex flex-col items-center py-14 text-center">
      <div className="mb-4 rounded-2xl bg-brand-50 p-4 text-brand-600 dark:bg-brand-500/10 dark:text-brand-300"><Icon className="h-7 w-7" /></div>
      <h3 className="font-semibold">{title}</h3>
      {text && <p className="mt-1 max-w-sm text-sm text-slate-500">{text}</p>}
      {action && <div className="mt-5">{action}</div>}
    </motion.div>
  );
}

export function PageHeader({ title, subtitle, actions, eyebrow }) {
  return (
    <motion.div initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} className="mb-7 flex flex-wrap items-end justify-between gap-4">
      <div>
        {eyebrow && <p className="mb-1 text-xs font-bold uppercase tracking-widest text-brand-600 dark:text-brand-400">{eyebrow}</p>}
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{title}</h1>
        {subtitle && <p className="mt-1.5 max-w-2xl text-sm text-slate-500 dark:text-slate-400">{subtitle}</p>}
      </div>
      {actions && <div className="flex flex-wrap gap-2">{actions}</div>}
    </motion.div>
  );
}

export function Alert({ tone = "info", title, children }) {
  const style = {
    info: "border-brand-200 bg-brand-50 text-brand-900 dark:border-brand-500/30 dark:bg-brand-500/10 dark:text-brand-100",
    warning: "border-amber-200 bg-amber-50 text-amber-900 dark:border-amber-500/30 dark:bg-amber-500/10 dark:text-amber-100",
    error: "border-rose-200 bg-rose-50 text-rose-900 dark:border-rose-500/30 dark:bg-rose-500/10 dark:text-rose-100",
    success: "border-emerald-200 bg-emerald-50 text-emerald-900 dark:border-emerald-500/30 dark:bg-emerald-500/10 dark:text-emerald-100",
  }[tone];
  const Icon = { info: Info, warning: AlertTriangle, error: XCircle, success: CheckCircle2 }[tone];
  return (
    <motion.div initial={{ opacity: 0, y: 6 }} animate={tone === "error" ? { opacity: 1, y: 0, x: [0, -6, 6, -3, 3, 0] } : { opacity: 1, y: 0 }}
      className={clsx("flex gap-3 rounded-xl border p-3.5 text-sm", style)}>
      <Icon className="mt-0.5 h-4 w-4 shrink-0" />
      <div>{title && <p className="font-semibold">{title}</p>}{children}</div>
    </motion.div>
  );
}

/** Children appear one after another (used for lists / grids). */
export const stagger = { hidden: {}, show: { transition: { staggerChildren: 0.06 } } };
export const fadeUp = { hidden: { opacity: 0, y: 16 }, show: { opacity: 1, y: 0, transition: { type: "spring", stiffness: 260, damping: 24 } } };

export function Logo({ light = false, size = "md" }) {
  const box = size === "lg" ? "h-11 w-11" : "h-9 w-9";
  return (
    <div className="flex items-center gap-2.5">
      <motion.div whileHover={{ rotate: -8, scale: 1.05 }} className={clsx("grid place-items-center rounded-xl bg-gradient-to-br from-brand-500 to-emerald-500 shadow-lg shadow-brand-600/30", box)}>
        <svg viewBox="0 0 24 24" className="h-5 w-5" fill="none" stroke="white" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round"><path d="M5 12.5l4.5 4.5L19 7.5" /></svg>
      </motion.div>
      <div className="leading-tight">
        <div className={clsx("text-lg font-extrabold tracking-tight", light ? "text-white" : "text-slate-900 dark:text-white")}>CivicVote</div>
        <div className={clsx("text-[10px] font-semibold uppercase tracking-[0.18em]", light ? "text-slate-400" : "text-slate-400")}>Verifiable elections</div>
      </div>
    </div>
  );
}
