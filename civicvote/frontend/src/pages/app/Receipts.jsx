import { Link } from "react-router-dom";
import { motion } from "framer-motion";
import { Copy, Fingerprint, Receipt } from "lucide-react";
import { Button, Card, EmptyState, PageHeader, Skeleton, fadeUp, stagger, useToast } from "../../components/ui";
import { useApi } from "../../lib/useApi";
import { fmtDate } from "../../lib/format";

export default function Receipts() {
  const toast = useToast();
  const { data, loading } = useApi("/votes/me");
  const elections = useApi("/elections?size=100");
  const title = (id) => elections.data?.content?.find((e) => e.electionId === id)?.title || `Election #${id}`;
  return (
    <>
      <PageHeader eyebrow="Receipts" title="My ballot receipts"
        subtitle="Each receipt is your ballot's SHA-256 hash in the election's tamper-evident chain. Keep it to prove your vote was included." />
      {loading ? <Skeleton className="h-48" /> : (data || []).length === 0 ? (
        <Card><EmptyState icon={Receipt} title="No ballots yet" text="Receipts appear here after you vote." action={<Link to="/app/elections"><Button>Find an election</Button></Link>} /></Card>
      ) : (
        <motion.div variants={stagger} initial="hidden" animate="show" className="space-y-3">
          {data.map((v) => (
            <motion.div key={v.voteId} variants={fadeUp} className="card flex flex-wrap items-center gap-4 p-5">
              <div className="rounded-xl bg-emerald-50 p-3 text-emerald-600 dark:bg-emerald-500/10 dark:text-emerald-400"><Fingerprint className="h-5 w-5" /></div>
              <div className="min-w-0 flex-1">
                <p className="font-bold">{title(v.electionId)}</p>
                <p className="text-xs text-slate-500">Ballot #{v.voteId} · {fmtDate(v.castAt)}</p>
                <p className="mt-1 truncate font-mono text-xs text-slate-500">{v.receipt || "legacy ballot (before the ledger)"}</p>
              </div>
              {v.receipt && <Button size="sm" variant="secondary" icon={Copy} onClick={() => { navigator.clipboard?.writeText(v.receipt); toast("Receipt copied", "success"); }}>Copy</Button>}
            </motion.div>
          ))}
        </motion.div>
      )}
    </>
  );
}
