import { Link } from "react-router-dom";
import { motion } from "framer-motion";
import { CheckCircle2, Fingerprint, ShieldCheck, Zap } from "lucide-react";
import { Logo } from "../ui";

/** Split screen used by sign-in and registration: animated brand panel + form. */
export default function AuthLayout({ children }) {
  const points = [
    [ShieldCheck, "JWT verified at the gateway and in every service"],
    [Fingerprint, "Each ballot sealed into a SHA-256 hash chain"],
    [Zap, "Self-healing: circuit breakers & load balancing"],
  ];
  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} className="grid min-h-screen lg:grid-cols-2">
      <div className="relative hidden overflow-hidden bg-ink-950 p-12 text-white lg:flex lg:flex-col lg:justify-between">
        <div className="absolute inset-0 bg-grid bg-[size:44px_44px] [mask-image:radial-gradient(ellipse_at_top_left,black_20%,transparent_70%)]" />
        <motion.div animate={{ x: [0, 40, 0], y: [0, 30, 0] }} transition={{ duration: 14, repeat: Infinity }} className="absolute -left-24 top-10 h-96 w-96 rounded-full bg-brand-600/30 blur-[110px]" />
        <motion.div animate={{ x: [0, -30, 0], y: [0, -40, 0] }} transition={{ duration: 12, repeat: Infinity }} className="absolute bottom-0 right-0 h-80 w-80 rounded-full bg-emerald-500/20 blur-[110px]" />
        <Link to="/" className="relative"><Logo light /></Link>
        <div className="relative">
          <motion.h2 initial={{ opacity: 0, y: 20 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.2 }} className="text-4xl font-extrabold leading-tight">
            Every vote counted.<br /><span className="gradient-text">Every change detected.</span>
          </motion.h2>
          <div className="mt-10 space-y-4">
            {points.map(([Icon, t], i) => (
              <motion.div key={t} initial={{ opacity: 0, x: -20 }} animate={{ opacity: 1, x: 0 }} transition={{ delay: 0.35 + i * 0.12 }} className="flex items-center gap-3 text-slate-300">
                <span className="rounded-lg bg-white/10 p-2"><Icon className="h-4 w-4 text-emerald-300" /></span>{t}
              </motion.div>
            ))}
          </div>
        </div>
        <p className="relative flex items-center gap-2 text-sm text-slate-500"><CheckCircle2 className="h-4 w-4" /> SOA & Microservices · Review 3</p>
      </div>
      <div className="flex items-center justify-center bg-slate-50 px-6 py-12 dark:bg-ink-950">
        <motion.div initial={{ opacity: 0, y: 24 }} animate={{ opacity: 1, y: 0 }} transition={{ duration: 0.5, ease: [0.16, 1, 0.3, 1] }} className="w-full max-w-md">
          <div className="mb-8 lg:hidden"><Link to="/"><Logo /></Link></div>
          {children}
        </motion.div>
      </div>
    </motion.div>
  );
}
