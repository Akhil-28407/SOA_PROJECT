import { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { CheckCircle2, Circle, Loader2, Play, XCircle } from "lucide-react";
import { Badge, Button, Card, Modal, PageHeader } from "../../components/ui";
import { buildChecks } from "../../lib/checks";

const GROUPS = {
  SETUP: "Setup", RV3: "Review 3 · OTP sign-in (new feature)", RV2: "Review 2 · JWT lifecycle, gateway & load balancing",
  R1: "Service discovery & resilience", R2: "REST API, status codes, validation", R3: "Security & role-based access", R4: "Database, transactions, audit ledger",
};

export default function LiveChecks() {
  const [rows, setRows] = useState([]);
  const [running, setRunning] = useState(false);
  const [sel, setSel] = useState(null);

  const run = async () => {
    setRunning(true);
    const { C, list } = buildChecks();
    C.ts = String(Date.now()).slice(-6);
    const state = list.map((c) => ({ ...c, state: "pending" }));
    setRows([...state]);
    for (const row of state) {
      row.state = "running"; setRows([...state]);
      try {
        const res = await row.run();
        row.res = res;
        let ok = res.status === row.expect, note = "";
        if (ok && row.extra) { const x = row.extra(res); if (x && x.info) row.info = x.info; else if (x !== true) { ok = false; note = String(x); } }
        row.state = ok ? "pass" : "fail"; row.note = ok ? "" : note || res.message;
        if (!ok && row.rubric === "SETUP") { setRows([...state]); break; }
      } catch (e) { row.state = "fail"; row.note = e.message; }
      setRows([...state]);
    }
    state.filter((r) => r.state === "pending").forEach((r) => { r.state = "fail"; r.note = "skipped"; });
    setRows([...state]);
    setRunning(false);
  };

  const scored = rows.filter((r) => r.rubric !== "SETUP");
  const pass = scored.filter((r) => r.state === "pass").length;
  const done = rows.filter((r) => r.state === "pass" || r.state === "fail").length;

  return (
    <>
      <PageHeader eyebrow="Verification" title="Live rubric checks"
        subtitle="Runs every rubric claim against the running microservices with fresh data. Click a row to see the exact response."
        actions={<Button icon={running ? undefined : Play} loading={running} onClick={run}>{running ? "Running…" : "Run all checks"}</Button>} />
      {rows.length > 0 && (
        <Card className="mb-6">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <p><span className="text-4xl font-extrabold">{pass}</span><span className="text-xl text-slate-400">/{scored.length}</span> <span className="text-slate-500">checks passed</span></p>
            {!running && <Badge tone={pass === scored.length ? "green" : "red"}>{pass === scored.length ? "ALL PASSED" : "FAILURES"}</Badge>}
          </div>
          <div className="mt-4 h-3 overflow-hidden rounded-full bg-slate-100 dark:bg-white/5">
            <motion.div animate={{ width: `${(done / rows.length) * 100}%` }} transition={{ ease: "easeOut" }}
              className={`h-full rounded-full ${running ? "animate-shimmer bg-[length:200%_100%] bg-gradient-to-r from-brand-500 via-sky-400 to-brand-500" : pass === scored.length ? "bg-gradient-to-r from-emerald-500 to-teal-400" : "bg-rose-500"}`} />
          </div>
        </Card>
      )}
      {rows.length === 0 && <Card className="py-16 text-center text-slate-500">Press <b>Run all checks</b> — about 10 seconds against the live system.</Card>}
      <div className="space-y-6">
        {Object.entries(GROUPS).map(([k, title]) => {
          const list = rows.filter((r) => r.rubric === k);
          if (!list.length) return null;
          return (
            <Card key={k} className="p-0">
              <h3 className="border-b border-slate-100 px-5 py-3 font-bold dark:border-white/10">{title}</h3>
              {list.map((r) => (
                <button key={r.name} onClick={() => r.res && setSel(r)} className="flex w-full items-center gap-3 border-b border-slate-50 px-5 py-2.5 text-left text-sm last:border-0 hover:bg-slate-50 dark:border-white/5 dark:hover:bg-white/5">
                  <AnimatePresence mode="wait">
                    <motion.span key={r.state} initial={{ scale: 0 }} animate={{ scale: 1 }} transition={{ type: "spring", stiffness: 500, damping: 20 }}>
                      {r.state === "pass" ? <CheckCircle2 className="h-5 w-5 text-emerald-500" /> : r.state === "fail" ? <XCircle className="h-5 w-5 text-rose-500" />
                        : r.state === "running" ? <Loader2 className="h-5 w-5 animate-spin text-brand-500" /> : <Circle className="h-5 w-5 text-slate-300" />}
                    </motion.span>
                  </AnimatePresence>
                  <span className="flex-1">{r.name}{r.note && <span className="block text-xs text-rose-500">{r.note}</span>}{r.info && <span className="block text-xs text-slate-500">{r.info}</span>}</span>
                  <span className="font-mono text-xs text-slate-400">expect {r.expect}</span>
                  {r.res && <span className={`w-10 rounded-md py-0.5 text-center font-mono text-xs font-bold text-white ${r.res.status === r.expect ? "bg-emerald-500" : "bg-rose-500"}`}>{r.res.status}</span>}
                </button>
              ))}
            </Card>
          );
        })}
      </div>
      <Modal open={!!sel} onClose={() => setSel(null)} title={sel?.name} width="max-w-2xl">
        {sel?.res && <pre className="max-h-[60vh] overflow-auto rounded-xl bg-ink-950 p-4 font-mono text-xs text-slate-200">{`HTTP ${sel.res.status} · ${sel.res.ms} ms${sel.res.corr ? ` · ${sel.res.corr}` : ""}\n\n`}{typeof sel.res.body === "string" ? sel.res.body : JSON.stringify(sel.res.body, null, 2)}</pre>}
      </Modal>
    </>
  );
}
