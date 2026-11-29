import { Link } from "react-router-dom";
import { motion } from "framer-motion";
import { ArrowRight, BarChart3, CalendarClock, CheckCircle2, FileCheck2, Gauge, Plus, Receipt, ShieldCheck, Users, Vote } from "lucide-react";
import { AnimatedNumber, Button, Card, EmptyState, PageHeader, Skeleton, fadeUp, stagger } from "../../components/ui";
import { ElectionCard } from "../../components/elections";
import { useAuth } from "../../lib/auth";
import { useApi } from "../../lib/useApi";
import { useServices } from "../../lib/useServices";
import { timeLeft } from "../../lib/format";

function Stat({ icon: Icon, label, value, tone, loading }) {
  return (
    <motion.div variants={fadeUp}>
      <Card hover className="flex items-center gap-4">
        <div className={`rounded-xl bg-gradient-to-br p-3 text-white shadow-lg ${tone}`}><Icon className="h-5 w-5" /></div>
        <div>
          <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</p>
          {loading ? <Skeleton className="mt-1 h-7 w-12" /> : <AnimatedNumber value={value} className="text-2xl font-extrabold" />}
        </div>
      </Card>
    </motion.div>
  );
}

export default function Dashboard() {
  const { user, isAdmin } = useAuth();
  const active = useApi("/elections?status=ACTIVE&size=6");
  const upcoming = useApi("/elections?status=UPCOMING&size=1");
  const closed = useApi("/elections?status=CLOSED&size=1");
  const mine = useApi("/votes/me");
  const users = useApi("/users?size=1", { skip: !isAdmin });
  const { up } = useServices(8000);
  const votedIds = new Set((mine.data || []).map((v) => v.electionId));
  const hour = new Date().getHours();
  const greet = hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening";

  return (
    <>
      <PageHeader eyebrow={isAdmin ? "Administrator" : "Voter"} title={`${greet}, ${user.username} 👋`}
        subtitle={isAdmin ? "Run elections, manage voters and verify the integrity of every ballot." : "Cast your vote in open elections and keep your verifiable receipts."}
        actions={isAdmin
          ? <Link to="/app/elections?create=1"><Button icon={Plus}>New election</Button></Link>
          : <Link to="/app/elections"><Button icon={Vote}>Browse elections</Button></Link>} />

      <motion.div variants={stagger} initial="hidden" animate="show" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Stat icon={Vote} label="Active elections" value={active.data?.totalElements} loading={active.loading} tone="from-emerald-500 to-teal-500 shadow-emerald-500/30" />
        <Stat icon={CalendarClock} label="Upcoming" value={upcoming.data?.totalElements} loading={upcoming.loading} tone="from-sky-500 to-brand-500 shadow-sky-500/30" />
        {isAdmin
          ? <Stat icon={Users} label="Registered users" value={users.data?.totalElements} loading={users.loading} tone="from-brand-500 to-indigo-600 shadow-brand-500/30" />
          : <Stat icon={Receipt} label="Ballots cast" value={(mine.data || []).length} loading={mine.loading} tone="from-brand-500 to-indigo-600 shadow-brand-500/30" />}
        {isAdmin
          ? <Stat icon={Gauge} label="Services online" value={up} tone="from-amber-500 to-orange-500 shadow-amber-500/30" />
          : <Stat icon={BarChart3} label="Closed (results)" value={closed.data?.totalElements} loading={closed.loading} tone="from-amber-500 to-orange-500 shadow-amber-500/30" />}
      </motion.div>

      <div className="mt-10 flex items-center justify-between">
        <h2 className="text-lg font-bold">Open for voting</h2>
        <Link to="/app/elections" className="flex items-center gap-1 text-sm font-semibold text-brand-600 hover:gap-2 dark:text-brand-300">All elections <ArrowRight className="h-4 w-4" /></Link>
      </div>
      {active.loading ? (
        <div className="mt-4 grid gap-4 md:grid-cols-2 lg:grid-cols-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-44" />)}</div>
      ) : (active.data?.content || []).length === 0 ? (
        <Card className="mt-4"><EmptyState icon={Vote} title="No elections are open right now" text={isAdmin ? "Create an election and add candidates to get started." : "You'll see elections here as soon as voting opens."} /></Card>
      ) : (
        <motion.div variants={stagger} initial="hidden" animate="show" className="mt-4 grid gap-4 md:grid-cols-2 lg:grid-cols-3">
          {active.data.content.map((e) => <ElectionCard key={e.electionId} e={e} />)}
        </motion.div>
      )}

      {!isAdmin && (active.data?.content || []).length > 0 && (
        <Card className="mt-8">
          <h2 className="mb-4 font-bold">Your voting checklist</h2>
          <div className="space-y-2">
            {active.data.content.map((e) => (
              <div key={e.electionId} className="flex items-center justify-between rounded-xl bg-slate-50 px-4 py-3 dark:bg-white/5">
                <div className="flex items-center gap-3">
                  {votedIds.has(e.electionId) ? <CheckCircle2 className="h-5 w-5 text-emerald-500" /> : <span className="h-5 w-5 rounded-full border-2 border-slate-300" />}
                  <span className="font-medium">{e.title}</span><span className="text-xs text-slate-500">{timeLeft(e.endDate)}</span>
                </div>
                {votedIds.has(e.electionId) ? <span className="text-sm font-semibold text-emerald-600 dark:text-emerald-400">Voted ✓</span>
                  : <Link to={`/app/vote/${e.electionId}`}><Button size="sm" icon={Vote}>Vote now</Button></Link>}
              </div>
            ))}
          </div>
        </Card>
      )}

      {isAdmin && (
        <motion.div initial={{ opacity: 0, y: 16 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.2 }}
          className="mt-8 grid gap-4 md:grid-cols-3">
          {[["/app/admin/audit", FileCheck2, "Verify the ledger", "Re-compute every election's SHA-256 hash chain."],
            ["/app/admin/system", Gauge, "System health", "Live Eureka registry, health and load balancing."],
            ["/app/admin/checks", ShieldCheck, "Live rubric checks", "Run 40+ end-to-end checks against the platform."]].map(([to, Icon, t, d]) => (
            <Link key={to} to={to}><Card hover className="h-full"><Icon className="h-6 w-6 text-brand-500" /><h3 className="mt-3 font-bold">{t}</h3><p className="mt-1 text-sm text-slate-500">{d}</p></Card></Link>
          ))}
        </motion.div>
      )}
    </>
  );
}

