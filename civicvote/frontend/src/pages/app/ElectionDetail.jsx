import { useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { AnimatePresence, motion } from "framer-motion";
import { ArrowLeft, BarChart3, CalendarClock, CheckCircle2, Pencil, Plus, Trash2, UserRound, Vote } from "lucide-react";
import { Alert, Button, Card, EmptyState, Field, Modal, Skeleton, StatusBadge, fadeUp, stagger, useToast } from "../../components/ui";
import { ElectionFormModal } from "../../components/elections";
import { useAuth } from "../../lib/auth";
import { useApi } from "../../lib/useApi";
import { errorText, http } from "../../lib/api";
import { fmtDate, timeLeft } from "../../lib/format";

export default function ElectionDetail() {
  const { id } = useParams();
  const { isAdmin } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const { data: e, loading, res, reload } = useApi(`/elections/${id}`);
  const status = useApi(`/votes/status/${id}`, { skip: isAdmin });
  const [editing, setEditing] = useState(false);
  const [adding, setAdding] = useState(false);
  const [cand, setCand] = useState({ candidateName: "", description: "" });
  const [candErr, setCandErr] = useState(null);

  if (loading && !e) return <div className="space-y-4"><Skeleton className="h-32" /><Skeleton className="h-64" /></div>;
  if (!e) return <Card><EmptyState title="Election not found" text={res?.message} action={<Link to="/app/elections"><Button variant="secondary">Back to elections</Button></Link>} /></Card>;

  const addCandidate = async (ev) => {
    ev.preventDefault();
    const r = await http.post(`/elections/${id}/candidates`, cand);
    if (r.ok) { toast(`${r.data.candidateName} added`, "success"); setAdding(false); setCand({ candidateName: "", description: "" }); setCandErr(null); reload(); }
    else setCandErr(errorText(r));
  };
  const removeCandidate = async (c) => {
    const r = await http.del(`/elections/${id}/candidates/${c.candidateId}`);
    r.ok ? (toast(`${c.candidateName} removed`, "success"), reload()) : toast(errorText(r), "warning");
  };
  const remove = async () => {
    if (!confirm(`Delete "${e.title}"? Active elections are protected.`)) return;
    const r = await http.del(`/elections/${id}`);
    r.ok ? (toast("Election deleted", "success"), navigate("/app/elections")) : toast(errorText(r), "warning");
  };
  const hasVoted = status.data?.hasVoted;

  return (
    <>
      <Link to="/app/elections" className="mb-5 inline-flex items-center gap-1.5 text-sm font-medium text-slate-500 hover:text-slate-900 dark:hover:text-white"><ArrowLeft className="h-4 w-4" /> Elections</Link>
      <motion.div initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} className="card relative overflow-hidden p-8">
        <div className="absolute -right-24 -top-24 h-64 w-64 rounded-full bg-brand-500/10 blur-3xl" />
        <div className="relative flex flex-wrap items-start justify-between gap-6">
          <div className="max-w-2xl">
            <StatusBadge status={e.status} />
            <h1 className="mt-3 text-3xl font-extrabold tracking-tight">{e.title}</h1>
            <p className="mt-2 text-slate-500 dark:text-slate-400">{e.description || "No description provided."}</p>
            <div className="mt-5 flex flex-wrap gap-x-6 gap-y-2 text-sm text-slate-500">
              <span className="flex items-center gap-1.5"><CalendarClock className="h-4 w-4" />{fmtDate(e.startDate)} → {fmtDate(e.endDate)}</span>
              {e.status === "ACTIVE" && <span className="font-semibold text-emerald-600 dark:text-emerald-400">{timeLeft(e.endDate)}</span>}
            </div>
          </div>
          <div className="flex flex-wrap gap-2">
            {!isAdmin && e.status === "ACTIVE" && (hasVoted
              ? <span className="flex items-center gap-2 rounded-xl bg-emerald-50 px-4 py-2.5 text-sm font-semibold text-emerald-700 dark:bg-emerald-500/10 dark:text-emerald-300"><CheckCircle2 className="h-4 w-4" /> You voted</span>
              : <Link to={`/app/vote/${id}`}><Button size="lg" icon={Vote}>Vote now</Button></Link>)}
            {(isAdmin || e.status === "CLOSED") && <Link to={`/app/results?election=${id}`}><Button variant="secondary" icon={BarChart3}>Results</Button></Link>}
            {isAdmin && <Button variant="secondary" icon={Pencil} onClick={() => setEditing(true)}>Edit</Button>}
            {isAdmin && <Button variant="danger" icon={Trash2} onClick={remove}>Delete</Button>}
          </div>
        </div>
      </motion.div>

      <div className="mb-4 mt-10 flex items-center justify-between">
        <h2 className="text-lg font-bold">Candidates <span className="text-slate-400">({e.candidates.length})</span></h2>
        {isAdmin && e.status !== "CLOSED" && <Button size="sm" icon={Plus} onClick={() => setAdding(true)}>Add candidate</Button>}
      </div>
      {e.candidates.length === 0 ? (
        <Card><EmptyState icon={UserRound} title="No candidates yet" text={isAdmin ? "Add candidates before voting opens." : "Candidates will appear here."} /></Card>
      ) : (
        <motion.div variants={stagger} initial="hidden" animate="show" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <AnimatePresence>
            {e.candidates.map((c, i) => (
              <motion.div key={c.candidateId} variants={fadeUp} layout exit={{ opacity: 0, scale: 0.9 }} className="card flex items-start gap-4 p-5">
                <div className="grid h-12 w-12 shrink-0 place-items-center rounded-2xl text-lg font-bold text-white" style={{ background: `hsl(${(i * 67 + 230) % 360} 70% 55%)` }}>
                  {c.candidateName.split(" ").map((w) => w[0]).slice(0, 2).join("")}
                </div>
                <div className="min-w-0 flex-1">
                  <p className="font-bold">{c.candidateName}</p>
                  <p className="text-sm text-slate-500">{c.description || "Independent"}</p>
                </div>
                {isAdmin && e.status === "UPCOMING" && (
                  <button onClick={() => removeCandidate(c)} className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600 dark:hover:bg-rose-500/10" aria-label="Remove"><Trash2 className="h-4 w-4" /></button>
                )}
              </motion.div>
            ))}
          </AnimatePresence>
        </motion.div>
      )}
      {isAdmin && e.status === "ACTIVE" && <p className="mt-3 text-xs text-slate-500">Candidates are frozen while voting is in progress (tamper-resistance).</p>}

      <Modal open={adding} onClose={() => setAdding(false)} title="Add candidate">
        <form onSubmit={addCandidate} className="space-y-4">
          <Field label="Name"><input className="input" required minLength={2} value={cand.candidateName} onChange={(ev) => setCand({ ...cand, candidateName: ev.target.value })} /></Field>
          <Field label="Party / manifesto"><input className="input" value={cand.description} onChange={(ev) => setCand({ ...cand, description: ev.target.value })} /></Field>
          {candErr && <Alert tone="error">{candErr}</Alert>}
          <div className="flex justify-end gap-2"><Button type="button" variant="secondary" onClick={() => setAdding(false)}>Cancel</Button><Button type="submit">Add</Button></div>
        </form>
      </Modal>
      {editing && <ElectionFormModal open={editing} election={e} onClose={() => setEditing(false)} onSaved={() => { toast("Election updated", "success"); reload(); }} />}
    </>
  );
}
