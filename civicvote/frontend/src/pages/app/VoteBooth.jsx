import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import { AnimatePresence, motion } from "framer-motion";
import { ArrowLeft, Check, CheckCircle2, Copy, Fingerprint, Lock, ShieldCheck, Vote } from "lucide-react";
import clsx from "clsx";
import { Alert, Button, Card, EmptyState, Modal, Skeleton, StatusBadge, fadeUp, stagger, useToast } from "../../components/ui";
import Confetti from "../../components/ui/Confetti";
import { useAuth } from "../../lib/auth";
import { useApi } from "../../lib/useApi";
import { errorText, http } from "../../lib/api";
import { fmtDate, timeLeft } from "../../lib/format";

function Success({ receipt, election }) {
  const toast = useToast();
  return (
    <motion.div initial={{ opacity: 0, scale: 0.95 }} animate={{ opacity: 1, scale: 1 }} className="relative mx-auto max-w-xl">
      <Confetti />
      <Card className="relative overflow-hidden p-10 text-center">
        <motion.div initial={{ scale: 0, rotate: -45 }} animate={{ scale: 1, rotate: 0 }} transition={{ type: "spring", stiffness: 200, damping: 12, delay: 0.1 }}
          className="mx-auto grid h-20 w-20 place-items-center rounded-full bg-gradient-to-br from-emerald-500 to-teal-500 text-white shadow-xl shadow-emerald-500/40">
          <motion.svg viewBox="0 0 24 24" className="h-10 w-10" fill="none" stroke="currentColor" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round">
            <motion.path d="M5 12.5l4.5 4.5L19 7.5" initial={{ pathLength: 0 }} animate={{ pathLength: 1 }} transition={{ delay: 0.4, duration: 0.5 }} />
          </motion.svg>
        </motion.div>
        <h2 className="mt-6 text-2xl font-extrabold">Your vote is recorded</h2>
        <p className="mt-2 text-slate-500">{election.title} · {fmtDate(receipt.castAt)}</p>
        <div className="mt-8 rounded-2xl border border-slate-200 bg-slate-50 p-5 text-left dark:border-white/10 dark:bg-ink-800">
          <p className="flex items-center gap-2 text-xs font-bold uppercase tracking-widest text-emerald-600 dark:text-emerald-400"><Fingerprint className="h-4 w-4" /> Verifiable receipt · SHA-256</p>
          <p className="mt-2 break-all font-mono text-sm">{receipt.receipt}</p>
          <button onClick={() => { navigator.clipboard?.writeText(receipt.receipt); toast("Receipt copied", "success"); }}
            className="mt-3 flex items-center gap-1.5 text-sm font-semibold text-brand-600 hover:underline dark:text-brand-300"><Copy className="h-4 w-4" /> Copy receipt</button>
        </div>
        <p className="mt-5 text-xs text-slate-500">Your ballot is linked into the election's tamper-evident hash chain. Only an anonymous tally (election + candidate) reached the Result Service.</p>
        <div className="mt-8 flex justify-center gap-3">
          <Link to="/app/receipts"><Button variant="secondary">My receipts</Button></Link>
          <Link to="/app"><Button>Back to dashboard</Button></Link>
        </div>
      </Card>
    </motion.div>
  );
}

export default function VoteBooth() {
  const { id } = useParams();
  const { isAdmin } = useAuth();
  const { data: e, loading } = useApi(`/elections/${id}`);
  const status = useApi(`/votes/status/${id}`);
  const [choice, setChoice] = useState(null);
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [receipt, setReceipt] = useState(null);

  if (loading || status.loading) return <div className="space-y-4"><Skeleton className="h-28" /><div className="grid gap-4 md:grid-cols-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-40" />)}</div></div>;
  if (!e) return <Card><EmptyState title="Election not found" /></Card>;
  if (receipt) return <Success receipt={receipt} election={e} />;

  const blocked = isAdmin ? "Administrators cannot vote — separation of duties keeps those who run an election out of its ballot box."
    : status.data?.hasVoted ? `You already voted in this election (${fmtDate(status.data.votedAt)}). One voter, one vote.`
    : e.status !== "ACTIVE" ? `Voting is ${e.status === "UPCOMING" ? "not open yet" : "closed"} for this election.` : null;

  const cast = async () => {
    setBusy(true); setError(null);
    const r = await http.post("/votes", { electionId: Number(id), candidateId: choice.candidateId });
    setBusy(false); setConfirming(false);
    r.ok ? setReceipt(r.data) : setError(errorText(r));
  };

  return (
    <>
      <Link to={`/app/elections/${id}`} className="mb-5 inline-flex items-center gap-1.5 text-sm font-medium text-slate-500 hover:text-slate-900 dark:hover:text-white"><ArrowLeft className="h-4 w-4" /> Election details</Link>
      <div className="mb-8 flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="flex items-center gap-2 text-xs font-bold uppercase tracking-widest text-brand-600 dark:text-brand-400"><Vote className="h-4 w-4" /> Voting booth</p>
          <h1 className="mt-1 text-3xl font-extrabold tracking-tight">{e.title}</h1>
          <p className="mt-1 text-sm text-slate-500">{e.status === "ACTIVE" ? timeLeft(e.endDate) : ""} · choose exactly one candidate</p>
        </div>
        <StatusBadge status={e.status} />
      </div>

      {blocked && <div className="mb-6"><Alert tone="warning" title="You can't vote here">{blocked}</Alert></div>}
      {error && <div className="mb-6"><Alert tone="error" title="Vote not recorded">{error}</Alert></div>}

      <motion.div variants={stagger} initial="hidden" animate="show" className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
        {e.candidates.map((c, i) => {
          const selected = choice?.candidateId === c.candidateId;
          return (
            <motion.button key={c.candidateId} variants={fadeUp} disabled={!!blocked} onClick={() => setChoice(c)}
              whileHover={!blocked ? { y: -4 } : {}} whileTap={!blocked ? { scale: 0.98 } : {}}
              className={clsx("card relative overflow-hidden p-6 text-left transition disabled:cursor-not-allowed disabled:opacity-60",
                selected ? "ring-2 ring-brand-500 shadow-glow" : "hover:shadow-xl")}>
              <AnimatePresence>
                {selected && (
                  <motion.span initial={{ scale: 0 }} animate={{ scale: 1 }} exit={{ scale: 0 }} transition={{ type: "spring", stiffness: 400, damping: 18 }}
                    className="absolute right-4 top-4 grid h-7 w-7 place-items-center rounded-full bg-brand-600 text-white"><Check className="h-4 w-4" /></motion.span>
                )}
              </AnimatePresence>
              <div className="grid h-14 w-14 place-items-center rounded-2xl text-xl font-bold text-white" style={{ background: `hsl(${(i * 67 + 230) % 360} 70% 55%)` }}>
                {c.candidateName.split(" ").map((w) => w[0]).slice(0, 2).join("")}
              </div>
              <p className="mt-4 text-lg font-bold">{c.candidateName}</p>
              <p className="text-sm text-slate-500">{c.description || "Independent"}</p>
            </motion.button>
          );
        })}
      </motion.div>

      <AnimatePresence>
        {choice && !blocked && (
          <motion.div initial={{ y: 100, opacity: 0 }} animate={{ y: 0, opacity: 1 }} exit={{ y: 100, opacity: 0 }}
            className="sticky bottom-6 mt-8 flex flex-wrap items-center justify-between gap-4 rounded-2xl bg-ink-900 p-4 pl-6 text-white shadow-2xl ring-1 ring-white/10">
            <p>Selected: <b>{choice.candidateName}</b></p>
            <Button size="lg" icon={ShieldCheck} onClick={() => setConfirming(true)}>Review & cast vote</Button>
          </motion.div>
        )}
      </AnimatePresence>

      <Modal open={confirming} onClose={() => setConfirming(false)} title="Confirm your vote">
        <div className="rounded-xl bg-slate-50 p-4 dark:bg-ink-800">
          <p className="text-sm text-slate-500">You are voting for</p>
          <p className="text-xl font-bold">{choice?.candidateName}</p>
          <p className="text-sm text-slate-500">in {e.title}</p>
        </div>
        <p className="mt-4 flex items-start gap-2 text-sm text-slate-500"><Lock className="mt-0.5 h-4 w-4 shrink-0" /> Votes are final and cannot be changed. Your identity comes from your signed token, never from the form.</p>
        <div className="mt-6 flex justify-end gap-2">
          <Button variant="secondary" onClick={() => setConfirming(false)}>Go back</Button>
          <Button variant="success" icon={CheckCircle2} loading={busy} onClick={cast}>Cast my vote</Button>
        </div>
      </Modal>
    </>
  );
}
