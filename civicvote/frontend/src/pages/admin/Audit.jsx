import { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { Copy, FileCheck2, Link2, ShieldAlert, ShieldCheck, Terminal } from "lucide-react";
import { Button, Card, EmptyState, PageHeader, Skeleton, StatusBadge, useToast } from "../../components/ui";
import { useApi } from "../../lib/useApi";
import { errorText, http } from "../../lib/api";
import { fmtDate } from "../../lib/format";

function ChainViz({ total, verified, invalidAt }) {
  const n = Math.min(total, 12);
  return (
    <div className="flex flex-wrap items-center gap-1.5 py-2">
      <span className="rounded-md bg-slate-100 px-2 py-1 font-mono text-[10px] dark:bg-white/10">GENESIS</span>
      {Array.from({ length: n }, (_, i) => {
        const bad = invalidAt != null && i >= verified;
        return (
          <motion.div key={i} className="flex items-center gap-1.5" initial={{ opacity: 0, scale: 0.5 }} animate={{ opacity: 1, scale: 1 }} transition={{ delay: i * 0.08 }}>
            <Link2 className={`h-3 w-3 ${bad ? "text-rose-400" : "text-slate-400"}`} />
            <span className={`grid h-8 w-8 place-items-center rounded-lg text-[10px] font-bold text-white ${bad ? (i === verified ? "bg-rose-500 ring-4 ring-rose-500/30" : "bg-rose-300 dark:bg-rose-900") : "bg-emerald-500"}`}>#{i + 1}</span>
          </motion.div>
        );
      })}
      {total > n && <span className="text-xs text-slate-500">+{total - n} more</span>}
    </div>
  );
}

export default function Audit() {
  const toast = useToast();
  const { data, loading } = useApi("/elections?size=100&sort=id,desc");
  const [sel, setSel] = useState(null);
  const [report, setReport] = useState(null);
  const [count, setCount] = useState(null);
  const [busy, setBusy] = useState(false);

  const verify = async (e) => {
    setSel(e); setBusy(true); setReport(null);
    const [a, c] = await Promise.all([http.get(`/votes/audit/${e.electionId}`), http.get(`/votes/election/${e.electionId}/count`)]);
    setBusy(false);
    a.ok ? setReport(a.data) : toast(errorText(a), "error");
    setCount(c.ok ? c.data : null);
  };
  const sql = (sign) => `PGPASSWORD=postgres psql -h localhost -p 5433 -U postgres -d civicvote_voting -c "UPDATE votes SET cast_at = cast_at ${sign} interval '1 second' WHERE id = (SELECT min(id) FROM votes WHERE election_id = ${sel?.electionId ?? "<ID>"})"`;
  const copy = (t) => { navigator.clipboard?.writeText(t); toast("Command copied", "success"); };

  return (
    <>
      <PageHeader eyebrow="Integrity" title="Audit ledger"
        subtitle="Every ballot stores voteHash = SHA-256(previousHash | election | candidate | voter | time). Re-computing the chain detects any edited, deleted or re-ordered vote." />
      <div className="grid gap-6 lg:grid-cols-[320px_1fr]">
        <Card className="h-fit p-3">
          <p className="px-2 pb-2 text-xs font-bold uppercase tracking-widest text-slate-500">Elections</p>
          {loading ? <Skeleton className="h-40" /> : (data?.content || []).map((e) => (
            <button key={e.electionId} onClick={() => verify(e)}
              className={`flex w-full items-center justify-between gap-2 rounded-xl px-3 py-2.5 text-left text-sm transition ${sel?.electionId === e.electionId ? "bg-brand-50 font-semibold text-brand-700 dark:bg-brand-500/10 dark:text-brand-300" : "hover:bg-slate-50 dark:hover:bg-white/5"}`}>
              <span className="truncate">{e.title}</span><StatusBadge status={e.status} />
            </button>
          ))}
        </Card>
        <div className="space-y-6">
          {!sel ? <Card><EmptyState icon={FileCheck2} title="Select an election to verify" text="The audit recomputes every hash and checks every link of the chain." /></Card>
            : busy ? <Skeleton className="h-64" /> : report && (
              <AnimatePresence mode="wait">
                <motion.div key={report.auditedAt} initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }}>
                  <Card className={`overflow-hidden border-2 ${report.chainValid ? "border-emerald-200 dark:border-emerald-500/30" : "border-rose-300 dark:border-rose-500/40"}`}>
                    <div className="flex items-start gap-4">
                      <motion.div initial={{ scale: 0, rotate: -30 }} animate={{ scale: 1, rotate: 0 }} transition={{ type: "spring", stiffness: 260, damping: 14 }}
                        className={`rounded-2xl p-4 text-white ${report.chainValid ? "bg-gradient-to-br from-emerald-500 to-teal-500" : "bg-gradient-to-br from-rose-500 to-red-600"}`}>
                        {report.chainValid ? <ShieldCheck className="h-8 w-8" /> : <ShieldAlert className="h-8 w-8" />}
                      </motion.div>
                      <div>
                        <h2 className="text-xl font-extrabold">{report.chainValid ? "Ledger intact" : "Tampering detected"}</h2>
                        <p className="text-sm text-slate-500">{report.message}</p>
                        <p className="mt-1 text-xs text-slate-400">Audited {fmtDate(report.auditedAt)}</p>
                      </div>
                    </div>
                    <ChainViz total={report.totalVotes - report.legacyUnhashedVotes} verified={report.verifiedVotes} invalidAt={report.firstInvalidVoteId} />
                    <div className="mt-4 grid grid-cols-2 gap-4 text-sm sm:grid-cols-4">
                      {[["Ballots", report.totalVotes], ["Verified", report.verifiedVotes], ["Legacy", report.legacyUnhashedVotes], ["First invalid", report.firstInvalidVoteId ?? "—"]].map(([k, v]) => (
                        <div key={k} className="rounded-xl bg-slate-50 p-3 dark:bg-white/5"><p className="text-xs text-slate-500">{k}</p><p className="text-lg font-bold">{v}</p></div>
                      ))}
                    </div>
                    <p className="mt-4 break-all font-mono text-xs text-slate-500">head: {report.headHash}</p>
                    <Button className="mt-4" variant="secondary" onClick={() => verify(sel)}>Re-verify</Button>
                  </Card>
                  {count && (
                    <Card className="mt-6">
                      <h3 className="font-bold">Turnout from the voting ledger</h3>
                      <p className="text-sm text-slate-500">{count.totalVotes} ballots · by candidate id: {Object.entries(count.votesByCandidate).map(([k, v]) => `#${k}: ${v}`).join(" · ") || "none"}</p>
                    </Card>
                  )}
                </motion.div>
              </AnimatePresence>
            )}
          <Card>
            <h3 className="flex items-center gap-2 font-bold"><Terminal className="h-5 w-5 text-brand-500" /> Live tamper demo</h3>
            <p className="mt-1 text-sm text-slate-500">Run in a terminal to modify one stored ballot directly in PostgreSQL, bypassing every API. Then click Re-verify.</p>
            {[["1 · Tamper", "+"], ["2 · Revert", "-"]].map(([l, s]) => (
              <div key={l} className="mt-3">
                <p className="mb-1 text-xs font-semibold text-slate-500">{l}</p>
                <div className="flex items-center gap-2"><code className="flex-1 overflow-x-auto whitespace-nowrap rounded-lg bg-ink-950 px-3 py-2 font-mono text-xs text-emerald-300">{sql(s)}</code>
                  <Button size="sm" variant="secondary" icon={Copy} onClick={() => copy(sql(s))} /></div>
              </div>
            ))}
          </Card>
        </div>
      </div>
    </>
  );
}
