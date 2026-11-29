import { useState } from "react";
import { motion } from "framer-motion";
import { Activity, Copy, Cpu, Database, ExternalLink, Network, Server, Shuffle } from "lucide-react";
import { Badge, Button, Card, PageHeader, StatusBadge, fadeUp, stagger, useToast } from "../../components/ui";
import { SERVICES, useServices } from "../../lib/useServices";
import { http } from "../../lib/api";

export default function SystemHealth() {
  const toast = useToast();
  const { services, up, loading } = useServices(4000);
  const [lb, setLb] = useState(null);
  const [target, setTarget] = useState("/elections?size=1");
  const byId = Object.fromEntries(services.map((s) => [s.serviceId, s]));

  const runLb = async () => {
    const counts = {};
    for (let i = 0; i < 12; i++) {
      const r = await http.get(target, { silent: true });
      const k = r.servedBy || `HTTP ${r.status}`;
      counts[k] = (counts[k] || 0) + 1;
      setLb({ ...counts });
    }
  };
  const cmd = (c) => { navigator.clipboard?.writeText(c); toast(`Copied: ${c}`, "success"); };

  return (
    <>
      <PageHeader eyebrow="Operations" title="System health"
        subtitle="Live from Eureka through the gateway: every instance's registry status, actuator health, database and latency, refreshed every 4 seconds."
        actions={<a href="http://localhost:8761" target="_blank" rel="noreferrer"><Button variant="secondary" icon={ExternalLink}>Eureka dashboard</Button></a>} />

      <Card className="mb-6 flex flex-wrap items-center gap-6">
        <div className="flex items-center gap-3"><Activity className="h-8 w-8 text-emerald-500" /><div><p className="text-3xl font-extrabold">{up}/5</p><p className="text-xs text-slate-500">services healthy</p></div></div>
        <div className="h-2 flex-1 overflow-hidden rounded-full bg-slate-100 dark:bg-white/5">
          <motion.div animate={{ width: `${(up / 5) * 100}%` }} transition={{ type: "spring", stiffness: 80 }} className={`h-full rounded-full ${up === 5 ? "bg-gradient-to-r from-emerald-500 to-teal-400" : "bg-gradient-to-r from-amber-500 to-rose-500"}`} />
        </div>
      </Card>

      <motion.div variants={stagger} initial="hidden" animate="show" className="grid gap-4 sm:grid-cols-2 xl:grid-cols-5">
        {SERVICES.map((id) => {
          const s = byId[id];
          const insts = s?.instances || [];
          return (
            <motion.div key={id} variants={fadeUp} className="card p-4">
              <div className="flex items-center justify-between"><Server className="h-5 w-5 text-brand-500" />
                {insts.length > 1 && <Badge tone="brand">{insts.length} instances</Badge>}</div>
              <p className="mt-3 font-bold">{id}</p>
              {loading ? <p className="text-xs text-slate-400">checking…</p> : insts.length === 0 ? <div className="mt-2"><StatusBadge status="DOWN" /><p className="mt-1 text-xs text-slate-500">not registered</p></div> :
                insts.map((i) => (
                  <div key={i.instanceId} className="mt-3 space-y-1.5 rounded-xl bg-slate-50 p-3 text-xs dark:bg-white/5">
                    <div className="flex items-center justify-between"><span className="text-slate-500">Eureka</span><StatusBadge status={i.eurekaStatus} /></div>
                    <div className="flex items-center justify-between"><span className="text-slate-500">Health</span><StatusBadge status={i.health} /></div>
                    {i.db && <div className="flex items-center justify-between"><span className="flex items-center gap-1 text-slate-500"><Database className="h-3 w-3" />DB</span><StatusBadge status={i.db} /></div>}
                    <p className="pt-1 font-mono text-[10px] text-slate-500">{i.instanceId} · {i.latencyMs ?? "—"} ms</p>
                  </div>
                ))}
            </motion.div>
          );
        })}
      </motion.div>

      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <Card>
          <h3 className="flex items-center gap-2 font-bold"><Shuffle className="h-5 w-5 text-brand-500" /> Load balancing</h3>
          <p className="mt-1 text-sm text-slate-500">Each response carries <code className="rounded bg-slate-100 px-1 dark:bg-white/10">X-Served-By</code>. Start a second instance and watch round-robin.</p>
          <div className="mt-4 flex flex-wrap gap-2">
            <select className="input w-auto" value={target} onChange={(e) => setTarget(e.target.value)}>
              <option value="/elections?size=1">ELECTION-SERVICE</option><option value="/votes/me">VOTING-SERVICE</option><option value="/auth/me">AUTH-SERVICE</option>
            </select>
            <Button icon={Network} onClick={runLb}>Send 12 requests</Button>
          </div>
          {lb && (
            <div className="mt-5 space-y-3">
              {Object.entries(lb).sort().map(([k, v], i) => (
                <div key={k}>
                  <div className="mb-1 flex justify-between text-sm"><span className="font-mono">{k}</span><span className="text-slate-500">{v}/12</span></div>
                  <div className="h-3 overflow-hidden rounded-full bg-slate-100 dark:bg-white/5"><motion.div animate={{ width: `${(v / 12) * 100}%` }} className={`h-full rounded-full ${i % 2 ? "bg-emerald-500" : "bg-brand-500"}`} /></div>
                </div>
              ))}
            </div>
          )}
        </Card>
        <Card>
          <h3 className="flex items-center gap-2 font-bold"><Cpu className="h-5 w-5 text-brand-500" /> Fault-tolerance demo</h3>
          <p className="mt-1 text-sm text-slate-500">Run inside <code>civicvote/</code>. Stop a service and the cards above turn red. Voting then fails safely with 503 (rolled back) and the gateway circuit breaker answers.</p>
          <div className="mt-4 space-y-2">
            {["./service.sh start election-service 8092", "./service.sh stop result-service", "./service.sh start result-service"].map((c) => (
              <div key={c} className="flex items-center gap-2"><code className="flex-1 rounded-lg bg-ink-950 px-3 py-2 font-mono text-xs text-emerald-300">{c}</code><Button size="sm" variant="secondary" icon={Copy} onClick={() => cmd(c)} /></div>
            ))}
          </div>
        </Card>
      </div>
    </>
  );
}
