import { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { AnimatePresence, motion } from "framer-motion";
import { ChevronLeft, ChevronRight, Plus, Search, Vote } from "lucide-react";
import { Button, Card, EmptyState, PageHeader, Skeleton, stagger, useToast } from "../../components/ui";
import { ElectionCard, ElectionFormModal } from "../../components/elections";
import { useAuth } from "../../lib/auth";
import { useApi } from "../../lib/useApi";

const FILTERS = [["", "All"], ["ACTIVE", "Active"], ["UPCOMING", "Upcoming"], ["CLOSED", "Closed"]];

export default function Elections() {
  const { isAdmin } = useAuth();
  const toast = useToast();
  const [params, setParams] = useSearchParams();
  const [status, setStatus] = useState("");
  const [search, setSearch] = useState("");
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(params.get("create") === "1");
  useEffect(() => { const t = setTimeout(() => { setQ(search); setPage(0); }, 300); return () => clearTimeout(t); }, [search]);

  const query = new URLSearchParams({ page, size: 9, sort: "id,desc", ...(status && { status }), ...(q && { search: q }) });
  const { data, loading, reload } = useApi(`/elections?${query}`);

  return (
    <>
      <PageHeader eyebrow="Elections" title="All elections" subtitle="Filter by status, search by title, and open any election for details, candidates and voting."
        actions={isAdmin && <Button icon={Plus} onClick={() => setCreating(true)}>New election</Button>} />

      <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
        <div className="flex rounded-xl bg-slate-100 p-1 dark:bg-ink-800">
          {FILTERS.map(([v, l]) => (
            <button key={v} onClick={() => { setStatus(v); setPage(0); }} className={`relative rounded-lg px-4 py-2 text-sm font-semibold ${status === v ? "text-slate-900 dark:text-white" : "text-slate-500"}`}>
              {status === v && <motion.span layoutId="filter" className="absolute inset-0 rounded-lg bg-white shadow dark:bg-ink-700" transition={{ type: "spring", stiffness: 400, damping: 32 }} />}
              <span className="relative">{l}</span>
            </button>
          ))}
        </div>
        <div className="relative w-full sm:w-72">
          <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input className="input pl-9" placeholder="Search elections…" value={search} onChange={(e) => setSearch(e.target.value)} />
        </div>
      </div>

      {loading && !data ? (
        <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">{[...Array(6)].map((_, i) => <Skeleton key={i} className="h-48" />)}</div>
      ) : (data?.content || []).length === 0 ? (
        <Card><EmptyState icon={Vote} title="No elections found" text={q || status ? "Try another filter or search term." : "Nothing here yet."}
          action={isAdmin && <Button icon={Plus} onClick={() => setCreating(true)}>Create the first election</Button>} /></Card>
      ) : (
        <AnimatePresence mode="wait">
          <motion.div key={`${status}-${q}-${page}`} variants={stagger} initial="hidden" animate="show" className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
            {data.content.map((e) => <ElectionCard key={e.electionId} e={e} />)}
          </motion.div>
        </AnimatePresence>
      )}

      {data && data.totalPages > 1 && (
        <div className="mt-8 flex items-center justify-center gap-3 text-sm">
          <Button size="sm" variant="secondary" icon={ChevronLeft} disabled={data.first} onClick={() => setPage((p) => p - 1)}>Prev</Button>
          <span className="text-slate-500">Page {data.page + 1} of {data.totalPages} · {data.totalElements} elections</span>
          <Button size="sm" variant="secondary" disabled={data.last} onClick={() => setPage((p) => p + 1)}>Next <ChevronRight className="h-4 w-4" /></Button>
        </div>
      )}

      {creating && (
        <ElectionFormModal open={creating} onClose={() => { setCreating(false); params.delete("create"); setParams(params, { replace: true }); }}
          onSaved={(e) => { toast(`Election "${e.title}" created`, "success"); reload(); }} />
      )}
    </>
  );
}
