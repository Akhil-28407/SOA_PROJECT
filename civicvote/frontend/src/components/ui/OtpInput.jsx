import { useEffect, useReducer, useRef } from "react";
import { motion } from "framer-motion";
import clsx from "clsx";

/**
 * Six digit boxes: auto-advance, backspace to previous, arrow keys, paste a whole code.
 * The digits live in a ref that is updated synchronously, so very fast typing (or a password
 * manager filling all boxes at once) never loses keystrokes between React renders.
 */
export default function OtpInput({ value, onChange, length = 6, error, disabled }) {
  const refs = useRef([]);
  const slots = useRef(Array(length).fill(""));
  const [, rerender] = useReducer((x) => x + 1, 0);

  // external changes (autofill button, reset after a wrong code) overwrite the boxes
  useEffect(() => {
    if (value !== slots.current.join("")) {
      slots.current = Array.from({ length }, (_, i) => value[i] || "");
      rerender();
    }
  }, [value, length]);

  const commit = () => { rerender(); onChange(slots.current.join("")); };
  const focus = (i) => refs.current[Math.max(0, Math.min(length - 1, i))]?.focus();

  const onInput = (i, e) => {
    const digits = e.target.value.replace(/\D/g, "");
    if (!digits) { e.target.value = slots.current[i]; return; }
    if (digits.length > 1) {                       // several digits arrived at once (autofill)
      digits.slice(0, length - i).split("").forEach((d, k) => { slots.current[i + k] = d; });
      commit(); focus(i + digits.length); return;
    }
    slots.current[i] = digits;
    commit(); focus(i + 1);
  };
  const onKey = (i, e) => {
    if (e.key === "Backspace") {
      e.preventDefault();
      if (slots.current[i]) slots.current[i] = "";
      else if (i > 0) { slots.current[i - 1] = ""; focus(i - 1); }
      commit();
    } else if (e.key === "ArrowLeft") { e.preventDefault(); focus(i - 1); }
    else if (e.key === "ArrowRight") { e.preventDefault(); focus(i + 1); }
  };
  const onPaste = (e) => {
    const code = e.clipboardData.getData("text").replace(/\D/g, "").slice(0, length);
    if (!code) return;
    e.preventDefault();
    slots.current = Array.from({ length }, (_, k) => code[k] || "");
    commit(); focus(code.length);
  };

  return (
    <motion.div className="flex justify-between gap-2" animate={error ? { x: [0, -8, 8, -5, 5, 0] } : {}} transition={{ duration: 0.4 }}>
      {slots.current.map((d, i) => (
        <motion.input
          key={i}
          ref={(el) => (refs.current[i] = el)}
          initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0, scale: d ? [1, 1.08, 1] : 1 }} transition={{ delay: d ? 0 : i * 0.05 }}
          inputMode="numeric" autoComplete={i === 0 ? "one-time-code" : "off"} disabled={disabled}
          aria-label={`Digit ${i + 1}`}
          value={d}
          onChange={(e) => onInput(i, e)} onKeyDown={(e) => onKey(i, e)} onPaste={onPaste}
          onFocus={(e) => e.target.select()}
          className={clsx(
            "h-14 w-full rounded-xl border-2 bg-white text-center text-2xl font-bold shadow-sm transition focus:outline-none focus:ring-4 dark:bg-ink-800",
            error ? "border-rose-400 focus:ring-rose-500/15" : d ? "border-brand-500 focus:ring-brand-500/15" : "border-slate-200 focus:border-brand-500 focus:ring-brand-500/15 dark:border-white/10"
          )}
        />
      ))}
    </motion.div>
  );
}
