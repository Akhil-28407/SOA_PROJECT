import { useEffect, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { Activity, ChevronDown, Trash2 } from "lucide-react";
import clsx from "clsx";
import { onRequestLog, requestLog } from "../../lib/api";

const tone = (s) => (s === 0 || s >= 500 ? "bg-rose-500" : s >= 400 ? "bg-amber-500" : "bg-emerald-500");

/** Floating "API activity" drawer: every request through the gateway with status, timing and tracing headers. */
export default function DevPanel() {
  const [open, setOpen] = useState(false);
  const [logs, setLogs] = useState([...requestLog]);
  const [sel, setSel] = useState(null);
  useEffect(() => onRequestLog((l) => setLogs([...l])), []);
  const last = logs[0];
  return (
    <>
      <motion.button onClick={() => setOpen((o) => !o)} whileHover={{ scale: 1.05 }} whileTap={{ scale: 0.95 }}
        className="fixed bottom-5 left-5 z-40 flex items-center gap-2 rounded-full bg-ink-900 px-4 py-2.5 text-xs font-semibold text-white shadow-2xl ring-1 ring-white/10 lg:left-[280px]">
        <Activity className="h-4 w-4 text-emerald-400" /> API activity
        <span className="rounded-full bg-white/10 px-2 py-0.5">{logs.length}</span>
        {last && <motion.span key={last.id} initial={{ scale: 0 }} animate={{ scale: 1 }} className={clsx("h-2 w-2 rounded-full", tone(last.status))} />}
      </motion.button>
      <AnimatePresence>
        {open && (
          <motion.div initial={{ y: "100%" }} animate={{ y: 0 }} exit={{ y: "100%" }} transition={{ type: "spring", damping: 30, stiffness: 300 }}
            className="fixed inset-x-0 bottom-0 z-40 max-h-[45vh] overflow-hidden rounded-t-2xl border-t border-white/10 bg-ink-950 text-slate-200 shadow-2xl lg:left-[260px]">
            <div className="flex items-center justify-between border-b border-white/10 px-5 py-3">
              <p className="text-sm font-semibold">Requests through the API Gateway <span className="font-normal text-slate-500">— status · time · correlation id · serving instance</span></p>
              <div className="flex gap-2">
                <button onClick={() => { requestLog.length = 0; setLogs([]); }} className="rounded-lg p-1.5 hover:bg-white/10" aria-label="Clear"><Trash2 className="h-4 w-4" /></button>
                <button onClick={() => setOpen(false)} className="rounded-lg p-1.5 hover:bg-white/10" aria-label="Close"><ChevronDown className="h-4 w-4" /></button>
              </div>
            </div>
            <div className="max-h-[38vh] overflow-y-auto font-mono text-xs">
              {logs.length === 0 && <p className="p-6 text-center text-slate-500">No requests yet.</p>}
              {logs.map((l) => (
                <div key={l.id} className="border-b border-white/5">
                  <button onClick={() => setSel(sel === l.id ? null : l.id)} className="grid w-full grid-cols-[56px_48px_1fr_70px_150px] items-center gap-3 px-5 py-2 text-left hover:bg-white/5">
                    <span className="font-bold">{l.method}</span>
                    <span className={clsx("rounded px-1.5 py-0.5 text-center text-[11px] font-bold text-white", tone(l.status))}>{l.status || "ERR"}</span>
                    <span className="truncate">{l.path}</span>
                    <span className="text-slate-500">{l.ms} ms</span>
                    <span className="truncate text-slate-500">{l.servedBy || (l.corr || "").slice(0, 8)}</span>
                  </button>
                  <AnimatePresence>
                    {sel === l.id && (
                      <motion.pre initial={{ height: 0 }} animate={{ height: "auto" }} exit={{ height: 0 }} className="overflow-hidden whitespace-pre-wrap break-all bg-black/30 px-5 text-[11px] text-slate-300">
                        <div className="py-3">{l.corr && `X-Correlation-Id: ${l.corr}\n`}{l.servedBy && `X-Served-By: ${l.servedBy}\n`}{l.payload && `\nRequest: ${l.payload}\n`}{"\n"}{typeof l.body === "string" ? l.body : JSON.stringify(l.body, null, 2)}</div>
                      </motion.pre>
                    )}
                  </AnimatePresence>
                </div>
              ))}
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </>
  );
}
