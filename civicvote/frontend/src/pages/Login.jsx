import { useEffect, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { AnimatePresence, motion } from "framer-motion";
import { ArrowLeft, KeyRound, Mail, MailCheck, RefreshCw, Shield, Sparkles, Timer } from "lucide-react";
import AuthLayout from "../components/layout/AuthLayout";
import OtpInput from "../components/ui/OtpInput";
import { Alert, Button, Field, useToast } from "../components/ui";
import { useAuth } from "../lib/auth";
import { errorText } from "../lib/api";
import { mmss } from "../lib/format";

const DEMO = { email: "admin@civicvote.edu", password: "AdminPass123!" };

function Tabs({ mode, setMode }) {
  const tabs = [["password", "Password", KeyRound], ["otp", "One-time code", Mail]];
  return (
    <div className="mb-6 grid grid-cols-2 rounded-xl bg-slate-100 p-1 dark:bg-ink-800">
      {tabs.map(([k, l, Icon]) => (
        <button key={k} onClick={() => setMode(k)} className={`relative flex items-center justify-center gap-2 rounded-lg py-2.5 text-sm font-semibold transition ${mode === k ? "text-slate-900 dark:text-white" : "text-slate-500"}`}>
          {mode === k && <motion.span layoutId="tab" className="absolute inset-0 rounded-lg bg-white shadow dark:bg-ink-700" transition={{ type: "spring", stiffness: 400, damping: 32 }} />}
          <span className="relative flex items-center gap-2"><Icon className="h-4 w-4" />{l}</span>
        </button>
      ))}
    </div>
  );
}

function PasswordForm({ onDone }) {
  const { loginWithPassword } = useAuth();
  const [form, setForm] = useState({ email: "", password: "" });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const submit = async (e) => {
    e.preventDefault();
    setBusy(true); setError(null);
    const r = await loginWithPassword(form.email, form.password);
    setBusy(false);
    r.ok ? onDone(r.data) : setError(errorText(r));
  };
  return (
    <motion.form key="pw" initial={{ opacity: 0, x: -20 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: 20 }} onSubmit={submit} className="space-y-4">
      <Field label="Email"><input className="input" type="email" required autoComplete="email" placeholder="you@university.edu" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} /></Field>
      <Field label="Password"><input className="input" type="password" required autoComplete="current-password" placeholder="••••••••" value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} /></Field>
      <AnimatePresence>{error && <Alert tone="error">{error}</Alert>}</AnimatePresence>
      <Button type="submit" loading={busy} className="w-full" size="lg">Sign in</Button>
      <button type="button" onClick={() => setForm(DEMO)} className="flex w-full items-center justify-center gap-2 rounded-xl border border-dashed border-brand-300 py-2.5 text-sm font-semibold text-brand-600 transition hover:bg-brand-50 dark:border-brand-500/40 dark:text-brand-300 dark:hover:bg-brand-500/10">
        <Sparkles className="h-4 w-4" /> Fill demo administrator
      </button>
    </motion.form>
  );
}

function OtpForm({ onDone }) {
  const { requestOtp, verifyOtp } = useAuth();
  const toast = useToast();
  const [step, setStep] = useState("email");
  const [email, setEmail] = useState("");
  const [code, setCode] = useState("");
  const [info, setInfo] = useState(null);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [expires, setExpires] = useState(0);
  const [resend, setResend] = useState(0);

  useEffect(() => {
    if (step !== "code") return;
    const t = setInterval(() => { setExpires((s) => Math.max(0, s - 1)); setResend((s) => Math.max(0, s - 1)); }, 1000);
    return () => clearInterval(t);
  }, [step]);

  const send = async (e) => {
    e?.preventDefault();
    setBusy(true); setError(null);
    const r = await requestOtp(email);
    setBusy(false);
    if (!r.ok) { setError(errorText(r)); return; }
    setInfo(r.data); setExpires(r.data.expiresInSeconds); setResend(r.data.resendAfterSeconds); setCode(""); setStep("code");
    toast(r.message, "success");
  };
  const verify = async (value = code) => {
    if (value.length !== 6) return;
    setBusy(true); setError(null);
    const r = await verifyOtp(email, value);
    setBusy(false);
    r.ok ? onDone(r.data) : (setError(errorText(r)), setCode(""));
  };
  useEffect(() => { if (code.length === 6 && step === "code" && !busy) verify(code); }, [code]); // eslint-disable-line

  return (
    <AnimatePresence mode="wait">
      {step === "email" ? (
        <motion.form key="otp-email" initial={{ opacity: 0, x: 20 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -20 }} onSubmit={send} className="space-y-4">
          <p className="text-sm text-slate-500">No password needed. We'll send a 6-digit code to your account's e-mail. It's valid for 5 minutes.</p>
          <Field label="Email"><input className="input" type="email" required autoComplete="email" placeholder="you@university.edu" value={email} onChange={(e) => setEmail(e.target.value)} /></Field>
          <AnimatePresence>{error && <Alert tone="error">{error}</Alert>}</AnimatePresence>
          <Button type="submit" loading={busy} className="w-full" size="lg" icon={MailCheck}>Send sign-in code</Button>
          <button type="button" onClick={() => setEmail(DEMO.email)} className="w-full text-center text-sm font-semibold text-brand-600 hover:underline dark:text-brand-300">Use demo administrator e-mail</button>
        </motion.form>
      ) : (
        <motion.div key="otp-code" initial={{ opacity: 0, x: 20 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -20 }} className="space-y-5">
          <div className="flex items-start gap-3 rounded-xl bg-brand-50 p-4 dark:bg-brand-500/10">
            <motion.div initial={{ scale: 0 }} animate={{ scale: 1 }} transition={{ type: "spring", delay: 0.1 }} className="rounded-full bg-brand-600 p-2 text-white"><MailCheck className="h-4 w-4" /></motion.div>
            <div className="text-sm">
              <p className="font-semibold">Check your inbox</p>
              <p className="text-slate-500 dark:text-slate-400">Code sent to <b className="text-slate-700 dark:text-slate-200">{email}</b></p>
            </div>
          </div>
          {info?.devCode && (
            <motion.div initial={{ opacity: 0, scale: 0.95 }} animate={{ opacity: 1, scale: 1 }} className="flex items-center justify-between gap-3 rounded-xl border border-dashed border-amber-300 bg-amber-50 p-3 text-sm dark:border-amber-500/40 dark:bg-amber-500/10">
              <span><b>Demo mode</b> (no mail server): code <span className="font-mono font-bold tracking-widest">{info.devCode}</span></span>
              <Button size="sm" variant="secondary" onClick={() => setCode(info.devCode)}>Autofill</Button>
            </motion.div>
          )}
          <OtpInput value={code} onChange={setCode} error={!!error} disabled={busy || expires === 0} />
          <AnimatePresence>{error && <Alert tone="error">{error}</Alert>}</AnimatePresence>
          <div className="flex items-center justify-between text-sm">
            <span className={`flex items-center gap-1.5 ${expires < 60 ? "text-rose-500" : "text-slate-500"}`}><Timer className="h-4 w-4" />{expires > 0 ? `Expires in ${mmss(expires)}` : "Code expired"}</span>
            <button disabled={resend > 0 || busy} onClick={send} className="flex items-center gap-1.5 font-semibold text-brand-600 disabled:cursor-not-allowed disabled:text-slate-400 dark:text-brand-300">
              <RefreshCw className="h-4 w-4" />{resend > 0 ? `Resend in ${resend}s` : "Resend code"}
            </button>
          </div>
          <Button className="w-full" size="lg" loading={busy} disabled={code.length !== 6} onClick={() => verify()}>Verify & sign in</Button>
          <button onClick={() => { setStep("email"); setError(null); }} className="flex w-full items-center justify-center gap-1.5 text-sm text-slate-500 hover:text-slate-800 dark:hover:text-white"><ArrowLeft className="h-4 w-4" /> Use a different e-mail</button>
        </motion.div>
      )}
    </AnimatePresence>
  );
}

export default function Login() {
  const [mode, setMode] = useState("password");
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();
  const done = (d) => { toast(`Welcome back, ${d.username}!`, "success"); navigate(location.state?.from || "/app", { replace: true }); };
  return (
    <AuthLayout>
      <h1 className="text-3xl font-extrabold tracking-tight">Welcome back</h1>
      <p className="mb-8 mt-2 text-slate-500">Sign in to vote, follow results or run elections.</p>
      <Tabs mode={mode} setMode={setMode} />
      <AnimatePresence mode="wait">{mode === "password" ? <PasswordForm key="p" onDone={done} /> : <OtpForm key="o" onDone={done} />}</AnimatePresence>
      <p className="mt-8 text-center text-sm text-slate-500">New to CivicVote? <Link to="/register" className="font-semibold text-brand-600 hover:underline dark:text-brand-300">Create an account</Link></p>
      <p className="mt-3 flex items-center justify-center gap-1.5 text-xs text-slate-400"><Shield className="h-3.5 w-3.5" /> Protected by JWT · codes are hashed and single-use</p>
    </AuthLayout>
  );
}
