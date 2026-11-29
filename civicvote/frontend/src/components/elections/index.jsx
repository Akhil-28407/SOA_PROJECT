import { useState } from "react";
import { Link } from "react-router-dom";
import { motion } from "framer-motion";
import { CalendarClock, ChevronRight, Users } from "lucide-react";
import { Alert, Button, Field, Modal, StatusBadge, fadeUp } from "../ui";
import { fmtDate, localISO, timeLeft } from "../../lib/format";
import { errorText, http } from "../../lib/api";

const accent = { ACTIVE: "from-emerald-500 to-teal-400", UPCOMING: "from-sky-500 to-brand-500", CLOSED: "from-slate-400 to-slate-500" };

export function ElectionCard({ e }) {
  return (
    <motion.div variants={fadeUp} layout whileHover={{ y: -5 }} className="card group relative overflow-hidden">
      <div className={`h-1.5 bg-gradient-to-r ${accent[e.status]}`} />
      <Link to={`/app/elections/${e.electionId}`} className="block p-5">
        <div className="flex items-start justify-between gap-3">
          <h3 className="font-bold leading-snug group-hover:text-brand-600 dark:group-hover:text-brand-300">{e.title}</h3>
          <StatusBadge status={e.status} />
        </div>
        <p className="mt-2 line-clamp-2 min-h-[2.5rem] text-sm text-slate-500 dark:text-slate-400">{e.description || "No description"}</p>
        <div className="mt-4 flex items-center justify-between text-xs text-slate-500">
          <span className="flex items-center gap-1.5"><Users className="h-3.5 w-3.5" />{e.candidateCount} candidates</span>
          <span className="flex items-center gap-1.5"><CalendarClock className="h-3.5 w-3.5" />
            {e.status === "ACTIVE" ? timeLeft(e.endDate) : e.status === "UPCOMING" ? `opens ${fmtDate(e.startDate)}` : `closed ${fmtDate(e.endDate)}`}</span>
        </div>
        <div className="mt-4 flex items-center gap-1 text-sm font-semibold text-brand-600 opacity-0 transition group-hover:opacity-100 dark:text-brand-300">
          Open <ChevronRight className="h-4 w-4 transition group-hover:translate-x-1" />
        </div>
      </Link>
    </motion.div>
  );
}

/** Create (POST) or edit (PATCH, only changed fields) an election. */
export function ElectionFormModal({ open, onClose, election, onSaved }) {
  const now = new Date();
  const initial = election
    ? { title: election.title, description: election.description || "", startDate: election.startDate.slice(0, 16), endDate: election.endDate.slice(0, 16) }
    : { title: "", description: "", startDate: localISO(new Date(+now + 60000)), endDate: localISO(new Date(+now + 7 * 864e5)) };
  const [form, setForm] = useState(initial);
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState(null);
  const [fieldErr, setFieldErr] = useState({});
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  const submit = async (ev) => {
    ev.preventDefault();
    setBusy(true); setErr(null); setFieldErr({});
    let r;
    if (election) {
      const body = Object.fromEntries(Object.entries(form).filter(([k, v]) => v !== initial[k]));
      r = await http.patch(`/elections/${election.electionId}`, body);
    } else {
      r = await http.post("/elections", form);
    }
    setBusy(false);
    if (r.ok) { onSaved(r.data); onClose(); }
    else { setErr(r.errors ? "Please fix the highlighted fields" : errorText(r)); setFieldErr(r.errors || {}); }
  };

  return (
    <Modal open={open} onClose={onClose} title={election ? `Edit election · version ${election.version}` : "Create election"}>
      <form onSubmit={submit} className="space-y-4">
        <Field label="Title" error={fieldErr.title}><input className="input" required minLength={3} value={form.title} onChange={set("title")} placeholder="Student Council 2026" /></Field>
        <Field label="Description" error={fieldErr.description}><textarea className="input" rows={3} value={form.description} onChange={set("description")} placeholder="What is this election about?" /></Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Opens" error={fieldErr.startDate}><input className="input" type="datetime-local" required value={form.startDate} onChange={set("startDate")} /></Field>
          <Field label="Closes" error={fieldErr.endDate || fieldErr.electionRequest || fieldErr.electionPatchRequest}><input className="input" type="datetime-local" required value={form.endDate} onChange={set("endDate")} /></Field>
        </div>
        {err && <Alert tone="error">{err}</Alert>}
        <div className="flex justify-end gap-2 pt-2">
          <Button type="button" variant="secondary" onClick={onClose}>Cancel</Button>
          <Button type="submit" loading={busy}>{election ? "Save changes" : "Create election"}</Button>
        </div>
      </form>
    </Modal>
  );
}
