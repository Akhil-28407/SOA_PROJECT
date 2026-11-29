import { useEffect, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { ChevronLeft, ChevronRight, Search, ShieldCheck, Trash2, UserCheck, UserPlus, UserX } from "lucide-react";
import { Alert, Badge, Button, Card, Field, Modal, PageHeader, Skeleton, useToast } from "../../components/ui";
import { useApi } from "../../lib/useApi";
import { errorText, http } from "../../lib/api";
import { useAuth } from "../../lib/auth";
import { fmtDate } from "../../lib/format";

function CreateUser({ open, onClose, onSaved }) {
  const [f, setF] = useState({ username: "", email: "", password: "", role: "VOTER" });
  const [err, setErr] = useState(null);
  const submit = async (e) => {
    e.preventDefault();
    const r = await http.post("/users", f);
    r.ok ? (onSaved(r.data), onClose()) : setErr(errorText(r));
  };
  return (
    <Modal open={open} onClose={onClose} title="Create user">
      <form onSubmit={submit} className="space-y-4">
        <Field label="Username"><input className="input" required value={f.username} onChange={(e) => setF({ ...f, username: e.target.value })} /></Field>
        <Field label="Email"><input className="input" type="email" required value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} /></Field>
        <Field label="Password"><input className="input" type="password" required value={f.password} onChange={(e) => setF({ ...f, password: e.target.value })} /></Field>
        <Field label="Role"><select className="input" value={f.role} onChange={(e) => setF({ ...f, role: e.target.value })}><option>VOTER</option><option>ADMIN</option></select></Field>
        {err && <Alert tone="error">{err}</Alert>}
        <div className="flex justify-end gap-2"><Button type="button" variant="secondary" onClick={onClose}>Cancel</Button><Button type="submit">Create</Button></div>
      </form>
    </Modal>
  );
}

export default function Users() {
  const { user: me } = useAuth();
  const toast = useToast();
  const [search, setSearch] = useState("");
  const [q, setQ] = useState("");
  const [role, setRole] = useState("");
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(false);
  useEffect(() => { const t = setTimeout(() => { setQ(search); setPage(0); }, 300); return () => clearTimeout(t); }, [search]);
  const query = new URLSearchParams({ page, size: 10, ...(q && { search: q }), ...(role && { role }) });
  const { data, loading, reload } = useApi(`/users?${query}`);

  const act = async (r, msg) => { r.ok ? (toast(msg, "success"), reload()) : toast(errorText(r), "warning"); };

  return (
    <>
      <PageHeader eyebrow="Administration" title="Users" subtitle="Promote, disable or remove accounts. Guard rails stop you locking yourself out or removing the last admin."
        actions={<Button icon={UserPlus} onClick={() => setCreating(true)}>Create user</Button>} />
      <Card className="p-0">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 p-4 dark:border-white/10">
          <div className="relative w-full sm:w-72"><Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input className="input pl-9" placeholder="Search name or e-mail" value={search} onChange={(e) => setSearch(e.target.value)} /></div>
          <select className="input w-auto" value={role} onChange={(e) => { setRole(e.target.value); setPage(0); }}><option value="">All roles</option><option>ADMIN</option><option>VOTER</option></select>
        </div>
        {loading && !data ? <div className="space-y-2 p-4">{[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-12" />)}</div> : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead><tr className="text-left text-xs uppercase tracking-wide text-slate-500">{["User", "Role", "Status", "Last sign-in", ""].map((h) => <th key={h} className="px-5 py-3 font-semibold">{h}</th>)}</tr></thead>
              <tbody>
                <AnimatePresence initial={false}>
                  {(data?.content || []).map((u, i) => (
                    <motion.tr key={u.userId} layout initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0, transition: { delay: i * 0.03 } }} exit={{ opacity: 0 }}
                      className="border-t border-slate-100 hover:bg-slate-50 dark:border-white/5 dark:hover:bg-white/5">
                      <td className="px-5 py-3"><div className="flex items-center gap-3">
                        <span className="grid h-9 w-9 place-items-center rounded-xl bg-gradient-to-br from-brand-500 to-emerald-500 text-sm font-bold uppercase text-white">{u.username[0]}</span>
                        <div><p className="font-semibold">{u.username} {u.userId === me.userId && <span className="text-xs text-slate-400">(you)</span>}</p><p className="text-xs text-slate-500">{u.email}</p></div></div></td>
                      <td className="px-5 py-3"><Badge tone={u.role === "ADMIN" ? "brand" : "gray"}>{u.role}</Badge></td>
                      <td className="px-5 py-3"><Badge tone={u.enabled ? "green" : "red"}>{u.enabled ? "Active" : "Disabled"}</Badge></td>
                      <td className="px-5 py-3 text-slate-500">{fmtDate(u.lastLoginAt)}</td>
                      <td className="px-5 py-3"><div className="flex justify-end gap-1.5">
                        <Button size="sm" variant="ghost" icon={ShieldCheck} onClick={async () => act(await http.patch(`/users/${u.userId}/role`, { role: u.role === "ADMIN" ? "VOTER" : "ADMIN" }), "Role updated")}>{u.role === "ADMIN" ? "Make voter" : "Make admin"}</Button>
                        <Button size="sm" variant="ghost" icon={u.enabled ? UserX : UserCheck} onClick={async () => act(await http.patch(`/users/${u.userId}/status`, { enabled: !u.enabled }), u.enabled ? "Account disabled" : "Account enabled")}>{u.enabled ? "Disable" : "Enable"}</Button>
                        <Button size="sm" variant="danger" icon={Trash2} onClick={async () => confirm(`Delete ${u.username}?`) && act(await http.del(`/users/${u.userId}`), "User deleted")} />
                      </div></td>
                    </motion.tr>
                  ))}
                </AnimatePresence>
              </tbody>
            </table>
          </div>
        )}
        {data && (
          <div className="flex items-center justify-between border-t border-slate-100 p-4 text-sm text-slate-500 dark:border-white/10">
            <span>{data.totalElements} users</span>
            <div className="flex items-center gap-2">
              <Button size="sm" variant="secondary" icon={ChevronLeft} disabled={data.first} onClick={() => setPage((p) => p - 1)} />
              <span>Page {data.page + 1} / {Math.max(1, data.totalPages)}</span>
              <Button size="sm" variant="secondary" disabled={data.last} onClick={() => setPage((p) => p + 1)}><ChevronRight className="h-4 w-4" /></Button>
            </div>
          </div>
        )}
      </Card>
      {creating && <CreateUser open={creating} onClose={() => setCreating(false)} onSaved={(u) => { toast(`${u.username} created as ${u.role}`, "success"); reload(); }} />}
    </>
  );
}
