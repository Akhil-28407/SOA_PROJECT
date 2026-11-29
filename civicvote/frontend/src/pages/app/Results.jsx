import { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { AnimatePresence, motion } from "framer-motion";
import { Crown, Lock, RefreshCw, Trophy } from "lucide-react";
import { AnimatedNumber, Badge, Card, EmptyState, PageHeader, Skeleton, StatusBadge } from "../../components/ui";
import { useAuth } from "../../lib/auth";
import { useApi } from "../../lib/useApi";
import { http } from "../../lib/api";

const BAR = ["from-brand-500 to-indigo-500", "from-sky-500 to-cyan-400", "from-emerald-500 to-teal-400", "from-amber-500 to-orange-400", "from-pink-500 to-rose-400"];

export default function Results() {
  const { isAdmin } = useAuth();
  const [params, setParams] = useSearchParams();
  const elections = useApi("/elections?size=100&sort=id,desc");
  const id = params.get("election") || "";
  const [res, setRes] = useState(null);
  const [loading, setLoading] = useState(false);
  const [live, setLive] = useState(false);

  const load = async (quiet) => {
    if (!id) return;
    if (!quiet) setLoading(true);
    const r = await http.get(`/results/${id}/summary`, { silent: quiet });
    setRes(r); setLoading(false);
  };
  useEffect(() => { setRes(null); load(); }, [id]); // eslint-disable-line
  useEffect(() => { if (!live) return; const t = setInterval(() => load(true), 4000); return () => clearInterval(t); }, [live, id]); // eslint-disable-line

  const list = elections.data?.content || [];
  const sel = list.find((e) => String(e.electionId) === id);
  const s = res?.ok ? res.data : null;

  return (
    <>
      <PageHeader eyebrow="Results" title="Election results"
        subtitle={isAdmin ? "Administrators see live tallies at any time." : "Results are published to voters once an election closes, so no early totals can sway the vote."}
        actions={isAdmin && id && (
          <button onClick={() => setLive((l) => !l)} className={`flex items-center gap-2 rounded-xl px-4 py-2.5 text-sm font-semibold ring-1 transition ${live ? "bg-emerald-50 text-emerald-700 ring-emerald-200 dark:bg-emerald-500/10 dark:text-emerald-300 dark:ring-emerald-500/30" : "ring-slate-200 dark:ring-white/10"}`}>
            <RefreshCw className={`h-4 w-4 ${live ? "animate-spin" : ""}`} /> {live ? "Live updating" : "Go live"}
          </button>)} />

      <div className="mb-6 flex gap-2 overflow-x-auto pb-2">
        {elections.loading ? <Skeleton className="h-10 w-full" /> : list.map((e) => (
          <button key={e.electionId} onClick={() => setParams({ election: e.electionId })}
            className={`relative shrink-0 rounded-xl px-4 py-2.5 text-sm font-semibold transition ${String(e.electionId) === id ? "text-white" : "bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-50 dark:bg-ink-900 dark:text-slate-300 dark:ring-white/10"}`}>
            {String(e.electionId) === id && <motion.span layoutId="res-tab" className="absolute inset-0 rounded-xl bg-gradient-to-r from-brand-600 to-indigo-500 shadow-glow" />}
            <span className="relative">{e.title}</span>
          </button>
        ))}
      </div>

      {!id ? (
        <Card><EmptyState icon={Trophy} title="Choose an election" text="Pick an election above to see its tally." /></Card>
      ) : loading && !res ? (
        <Skeleton className="h-80" />
      ) : res && !res.ok ? (
        <Card className="relative overflow-hidden">
          <EmptyState icon={Lock} title={res.status === 403 ? "Results are sealed until voting closes" : "Results unavailable"}
            text={res.message} action={sel && <StatusBadge status={sel.status} />} />
        </Card>
      ) : s && (
        <AnimatePresence mode="wait">
          <motion.div key={id} initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} className="grid gap-6 lg:grid-cols-3">
            <Card className="lg:col-span-1">
              <p className="text-xs font-bold uppercase tracking-widest text-slate-500">Total ballots</p>
              <AnimatedNumber value={s.totalVotes} className="mt-1 block text-5xl font-extrabold tracking-tight" />
              <div className="mt-6 rounded-2xl bg-gradient-to-br from-amber-50 to-orange-50 p-5 dark:from-amber-500/10 dark:to-orange-500/5">
                <p className="flex items-center gap-2 text-xs font-bold uppercase tracking-widest text-amber-700 dark:text-amber-300"><Crown className="h-4 w-4" /> {s.tie ? "Tie" : sel?.status === "CLOSED" ? "Winner" : "Leading"}</p>
                {s.leaders.length ? s.leaders.map((l) => (
                  <motion.p key={l.candidateId} initial={{ scale: 0.8, opacity: 0 }} animate={{ scale: 1, opacity: 1 }} transition={{ type: "spring", delay: 0.4 }} className="mt-2 text-xl font-extrabold">{l.candidateName}</motion.p>
                )) : <p className="mt-2 text-slate-500">No votes yet</p>}
              </div>
              {sel && <div className="mt-5 flex items-center gap-2 text-sm text-slate-500"><StatusBadge status={sel.status} /> {live && <Badge tone="green" pulse>live</Badge>}</div>}
            </Card>
            <Card className="lg:col-span-2">
              <h3 className="mb-6 font-bold">Tally by candidate</h3>
              <div className="space-y-5">
                {s.results.map((r, i) => (
                  <motion.div key={r.candidateId} layout initial={{ opacity: 0, x: -20 }} animate={{ opacity: 1, x: 0 }} transition={{ delay: i * 0.08 }}>
                    <div className="mb-2 flex items-center justify-between">
                      <span className="flex items-center gap-2 font-semibold">
                        <span className={`grid h-6 w-6 place-items-center rounded-full text-xs font-bold ${i === 0 && r.voteCount > 0 ? "bg-amber-400 text-white" : "bg-slate-100 text-slate-500 dark:bg-white/10"}`}>{i + 1}</span>
                        {r.candidateName}
                      </span>
                      <span className="text-sm text-slate-500"><b className="text-slate-900 dark:text-white">{r.voteCount}</b> votes · {r.percentage}%</span>
                    </div>
                    <div className="h-4 overflow-hidden rounded-full bg-slate-100 dark:bg-white/5">
                      <motion.div initial={{ width: 0 }} animate={{ width: `${Math.max(r.percentage, r.voteCount ? 2 : 0)}%` }} transition={{ duration: 1.1, delay: 0.2 + i * 0.1, ease: [0.16, 1, 0.3, 1] }}
                        className={`h-full rounded-full bg-gradient-to-r ${BAR[i % BAR.length]}`} />
                    </div>
                  </motion.div>
                ))}
              </div>
            </Card>
          </motion.div>
        </AnimatePresence>
      )}
    </>
  );
}
