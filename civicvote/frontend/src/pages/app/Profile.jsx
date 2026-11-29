import { useEffect, useState } from "react";
import { motion } from "framer-motion";
import { KeyRound, RefreshCw, ShieldCheck, TimerReset, UserRound } from "lucide-react";
import { Alert, Badge, Button, Card, Field, PageHeader, Skeleton, useToast } from "../../components/ui";
import { useApi } from "../../lib/useApi";
import { errorText, getSession, http, jwtPayload, sessionFromAuth, setSession } from "../../lib/api";
import { fmtDate, mmss, secondsLeft } from "../../lib/format";

function TokenCard() {
  const toast = useToast();
  const [, force] = useState(0);
  useEffect(() => { const t = setInterval(() => force((n) => n + 1), 1000); return () => clearInterval(t); }, []);
  const s = getSession();
  const access = jwtPayload(s?.token || ""), refresh = jwtPayload(s?.refreshToken || "");
  const aLeft = secondsLeft(access.exp || 0), rLeft = secondsLeft(refresh.exp || 0);
  const total = (access.exp - access.iat) || 900;
  const rotate = async () => {
    const r = await http.post("/auth/refresh", { refreshToken: s.refreshToken }, { token: null });
    r.ok ? (setSession(sessionFromAuth(r.data)), toast("Tokens rotated — new access + refresh token issued", "success")) : toast(errorText(r), "error");
  };
  return (
    <Card>
      <h3 className="flex items-center gap-2 font-bold"><TimerReset className="h-5 w-5 text-brand-500" /> Session tokens</h3>
      <p className="mt-1 text-sm text-slate-500">Short-lived access token, long-lived refresh token. Expired access tokens are renewed automatically.</p>
      <div className="mt-5 space-y-4">
        <div>
          <div className="mb-1.5 flex justify-between text-sm"><span className="font-semibold">Access token <Badge tone="brand">typ: {access.typ}</Badge></span><span className="font-mono">{mmss(aLeft)}</span></div>
          <div className="h-2 overflow-hidden rounded-full bg-slate-100 dark:bg-white/5"><motion.div animate={{ width: `${(aLeft / total) * 100}%` }} className="h-full bg-gradient-to-r from-brand-500 to-emerald-500" /></div>
        </div>
        <div className="flex justify-between text-sm"><span className="font-semibold">Refresh token <Badge tone="gray">typ: {refresh.typ}</Badge></span><span className="text-slate-500">{Math.floor(rLeft / 86400)}d {Math.floor((rLeft % 86400) / 3600)}h left</span></div>
      </div>
      <div className="mt-5 rounded-xl bg-slate-50 p-4 font-mono text-xs dark:bg-ink-800">
        {Object.entries({ sub: access.sub, userId: access.userId, role: access.role, iss: access.iss, jti: access.jti }).map(([k, v]) => (
          <p key={k}><span className="text-slate-400">{k}:</span> {String(v)}</p>
        ))}
      </div>
      <Button className="mt-5" variant="secondary" icon={RefreshCw} onClick={rotate}>Rotate tokens now</Button>
    </Card>
  );
}

export default function Profile() {
  const toast = useToast();
  const { data: me, loading } = useApi("/auth/me");
  const [form, setForm] = useState({ currentPassword: "", newPassword: "" });
  const [err, setErr] = useState(null);
  const [busy, setBusy] = useState(false);
  const change = async (e) => {
    e.preventDefault();
    setBusy(true); setErr(null);
    const r = await http.put("/users/me/password", form);
    setBusy(false);
    r.ok ? (toast("Password changed", "success"), setForm({ currentPassword: "", newPassword: "" })) : setErr(errorText(r));
  };
  return (
    <>
      <PageHeader eyebrow="Account" title="Profile & security" />
      <div className="grid gap-6 lg:grid-cols-2">
        <Card>
          {loading ? <Skeleton className="h-32" /> : (
            <div className="flex items-center gap-5">
              <motion.div initial={{ scale: 0.8 }} animate={{ scale: 1 }} className="grid h-20 w-20 place-items-center rounded-3xl bg-gradient-to-br from-brand-500 to-emerald-500 text-3xl font-extrabold uppercase text-white shadow-glow">{me?.username?.[0]}</motion.div>
              <div>
                <p className="text-xl font-bold">{me?.username}</p>
                <p className="text-sm text-slate-500">{me?.email}</p>
                <div className="mt-2 flex gap-2"><Badge tone={me?.role === "ADMIN" ? "brand" : "green"}>{me?.role}</Badge>{me?.enabled && <Badge tone="green">Active</Badge>}</div>
              </div>
            </div>
          )}
          <div className="mt-6 grid grid-cols-2 gap-4 text-sm">
            <div><p className="label">Member since</p><p>{fmtDate(me?.createdAt)}</p></div>
            <div><p className="label">Last sign-in</p><p>{fmtDate(me?.lastLoginAt)}</p></div>
          </div>
        </Card>
        <TokenCard />
        <Card className="lg:col-span-2">
          <h3 className="flex items-center gap-2 font-bold"><KeyRound className="h-5 w-5 text-brand-500" /> Change password</h3>
          <form onSubmit={change} className="mt-4 grid gap-4 sm:grid-cols-3 sm:items-end">
            <Field label="Current password"><input className="input" type="password" required value={form.currentPassword} onChange={(e) => setForm({ ...form, currentPassword: e.target.value })} /></Field>
            <Field label="New password"><input className="input" type="password" required minLength={8} value={form.newPassword} onChange={(e) => setForm({ ...form, newPassword: e.target.value })} /></Field>
            <Button type="submit" loading={busy} icon={ShieldCheck}>Update password</Button>
          </form>
          {err && <div className="mt-4"><Alert tone="error">{err}</Alert></div>}
          <p className="mt-4 flex items-center gap-2 text-xs text-slate-500"><UserRound className="h-3.5 w-3.5" /> Prefer no password? Sign in with a one-time code from the login page.</p>
        </Card>
      </div>
    </>
  );
}
