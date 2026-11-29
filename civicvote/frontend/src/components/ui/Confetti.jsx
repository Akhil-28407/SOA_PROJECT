import { motion } from "framer-motion";

const COLORS = ["#6366f1", "#10b981", "#f59e0b", "#0ea5e9", "#ec4899", "#a855f7"];

/** Lightweight confetti burst (no library): 60 pieces flying out and falling. */
export default function Confetti({ count = 60 }) {
  const pieces = Array.from({ length: count }, (_, i) => ({
    i, x: (Math.random() - 0.5) * 700, y: -(Math.random() * 380 + 120), r: Math.random() * 720 - 360,
    c: COLORS[i % COLORS.length], s: Math.random() * 6 + 6, d: Math.random() * 0.25,
  }));
  return (
    <div className="pointer-events-none absolute inset-0 overflow-visible">
      {pieces.map((p) => (
        <motion.span key={p.i} className="absolute left-1/2 top-1/2 rounded-sm"
          style={{ width: p.s, height: p.s * 0.45, background: p.c }}
          initial={{ x: 0, y: 0, opacity: 1, rotate: 0 }}
          animate={{ x: p.x, y: [0, p.y, p.y + 520], opacity: [1, 1, 0], rotate: p.r }}
          transition={{ duration: 2.4, delay: p.d, ease: [0.2, 0.7, 0.4, 1], times: [0, 0.35, 1] }} />
      ))}
    </div>
  );
}
