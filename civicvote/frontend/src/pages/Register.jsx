import { useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { AnimatePresence, motion } from "framer-motion";
import { Check, UserPlus } from "lucide-react";
import AuthLayout from "../components/layout/AuthLayout";
import { Alert, Button, Field, useToast } from "../components/ui";
import { useAuth } from "../lib/auth";
import { errorText } from "../lib/api";

function strength(pw) {
  const checks = [
    [pw.length >= 8, "8+ characters"], [/[A-Za-z]/.test(pw), "a letter"], [/\d/.test(pw), "a digit"],
    [/[^A-Za-z0-9]/.test(pw), "a symbol"], [pw.length >= 12, "12+ characters"],
  ];
  return { score: checks.filter(([ok]) => ok).length, checks };
}

export default function Register() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const [form, setForm] = useState({ username: "", email: "", password: "", confirm: "" });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [fieldErrors, setFieldErrors] = useState({});
  const s = useMemo(() => strength(form.password), [form.password]);
  const colors = ["bg-rose-500", "bg-rose-500", "bg-amber-500", "bg-amber-400", "bg-emerald-500", "bg-emerald-500"];

  const submit = async (e) => {
    e.preventDefault();
    if (form.password !== form.confirm) { setFieldErrors({ confirm: "Passwords do not match" }); return; }
    setBusy(true); setError(null); setFieldErrors({});
    const r = await register({ username: form.username, email: form.email, password: form.password });
    setBusy(false);
    if (r.ok) { toast(`Account created — welcome, ${r.data.username}!`, "success"); navigate("/app", { replace: true }); }
    else { setError(r.errors ? "Please fix the highlighted fields" : errorText(r)); setFieldErrors(r.errors || {}); }
  };
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  return (
    <AuthLayout>
      <h1 className="text-3xl font-extrabold tracking-tight">Create your account</h1>
      <p className="mb-8 mt-2 text-slate-500">Voter accounts are free. Administrators are appointed by an existing admin.</p>
      <form onSubmit={submit} className="space-y-4">
        <Field label="Username" error={fieldErrors.username}><input className="input" required placeholder="alice_2026" value={form.username} onChange={set("username")} /></Field>
        <Field label="Email" error={fieldErrors.email}><input className="input" type="email" required placeholder="alice@university.edu" value={form.email} onChange={set("email")} /></Field>
        <Field label="Password" error={fieldErrors.password}>
          <input className="input" type="password" required autoComplete="new-password" placeholder="At least 8 characters" value={form.password} onChange={set("password")} />
        </Field>
        <AnimatePresence>
          {form.password && (
            <motion.div initial={{ opacity: 0, height: 0 }} animate={{ opacity: 1, height: "auto" }} exit={{ opacity: 0, height: 0 }}>
              <div className="flex gap-1.5">{[0, 1, 2, 3, 4].map((i) => (
                <div key={i} className="h-1.5 flex-1 overflow-hidden rounded-full bg-slate-200 dark:bg-ink-700">
                  <motion.div animate={{ width: i < s.score ? "100%" : "0%" }} className={`h-full ${colors[s.score]}`} />
                </div>))}
              </div>
              <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1">{s.checks.map(([ok, t]) => (
                <span key={t} className={`flex items-center gap-1 text-xs ${ok ? "text-emerald-600 dark:text-emerald-400" : "text-slate-400"}`}><Check className="h-3 w-3" />{t}</span>))}
              </div>
            </motion.div>
          )}
        </AnimatePresence>
        <Field label="Confirm password" error={fieldErrors.confirm}><input className="input" type="password" required autoComplete="new-password" value={form.confirm} onChange={set("confirm")} /></Field>
        <AnimatePresence>{error && <Alert tone="error">{error}</Alert>}</AnimatePresence>
        <Button type="submit" loading={busy} size="lg" className="w-full" icon={UserPlus}>Create account</Button>
      </form>
      <p className="mt-8 text-center text-sm text-slate-500">Already registered? <Link to="/login" className="font-semibold text-brand-600 hover:underline dark:text-brand-300">Sign in</Link></p>
    </AuthLayout>
  );
}
