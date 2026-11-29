import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { AnimatePresence, motion, useScroll, useTransform } from "framer-motion";
import {
  ArrowRight, BadgeCheck, Boxes, Fingerprint, GitBranch, KeyRound, Layers, Lock, Network, Radar,
  ScrollText, ShieldCheck, Sparkles, Vote, Zap, CheckCircle2, Server, Database,
} from "lucide-react";
import { AnimatedNumber, Badge, Button, Logo, fadeUp, stagger } from "../components/ui";
import { useAuth } from "../lib/auth";
import { useServices } from "../lib/useServices";

const WORDS = ["secure", "transparent", "verifiable", "tamper-evident"];

function Navbar() {
  const { isAuthenticated } = useAuth();
  const [scrolled, setScrolled] = useState(false);
  useEffect(() => {
    const on = () => setScrolled(window.scrollY > 20);
    window.addEventListener("scroll", on);
    return () => window.removeEventListener("scroll", on);
  }, []);
  return (
    <motion.nav initial={{ y: -40, opacity: 0 }} animate={{ y: 0, opacity: 1 }} transition={{ duration: 0.6 }}
      className={`fixed inset-x-0 top-0 z-40 transition-all ${scrolled ? "border-b border-white/10 bg-ink-950/75 backdrop-blur-xl" : ""}`}>
      <div className="mx-auto flex max-w-7xl items-center justify-between px-6 py-4">
        <Link to="/"><Logo light /></Link>
        <div className="hidden items-center gap-8 text-sm font-medium text-slate-300 md:flex">
          {[["Features", "#features"], ["How it works", "#how"], ["Architecture", "#architecture"], ["Security", "#security"]].map(([l, h]) => (
            <a key={h} href={h} className="transition hover:text-white">{l}</a>
          ))}
        </div>
        <div className="flex items-center gap-2">
          {isAuthenticated ? (
            <Link to="/app"><Button size="sm" icon={ArrowRight}>Open dashboard</Button></Link>
          ) : (
            <>
              <Link to="/login" className="px-3 py-1.5 text-sm font-semibold text-slate-200 hover:text-white">Sign in</Link>
              <Link to="/register"><Button size="sm">Get started</Button></Link>
            </>
          )}
        </div>
      </div>
    </motion.nav>
  );
}

function RotatingWord() {
  const [i, setI] = useState(0);
  useEffect(() => { const t = setInterval(() => setI((x) => (x + 1) % WORDS.length), 2400); return () => clearInterval(t); }, []);
  return (
    <span className="relative inline-flex h-[1.15em] overflow-hidden align-bottom">
      <AnimatePresence mode="wait">
        <motion.span key={WORDS[i]} initial={{ y: "100%", opacity: 0 }} animate={{ y: 0, opacity: 1 }} exit={{ y: "-100%", opacity: 0 }}
          transition={{ duration: 0.45, ease: [0.16, 1, 0.3, 1] }} className="gradient-text">{WORDS[i]}</motion.span>
      </AnimatePresence>
    </span>
  );
}

function LiveStatus() {
  const { up, loading, error } = useServices(6000);
  const ok = !loading && !error && up === 5;
  return (
    <div className="inline-flex items-center gap-2 rounded-full border border-white/10 bg-white/5 px-3 py-1.5 text-xs font-medium text-slate-300 backdrop-blur">
      <span className="relative flex h-2 w-2">
        <span className={`absolute inline-flex h-full w-full animate-ping rounded-full ${ok ? "bg-emerald-400" : "bg-amber-400"} opacity-70`} />
        <span className={`relative inline-flex h-2 w-2 rounded-full ${ok ? "bg-emerald-400" : "bg-amber-400"}`} />
      </span>
      {loading ? "Checking platform status…" : error ? "Platform offline — run ./start-all.sh" : `${up}/5 microservices online · live from Eureka`}
    </div>
  );
}

/** Animated product preview: a ballot whose bars fill, a receipt hash that types itself, floating checks. */
function HeroVisual() {
  const cands = [["Aarav Sharma", "Tech Forward", 46], ["Diya Reddy", "Green Campus", 34], ["Rohan Varma", "Student Voice", 20]];
  const hash = "9f2c4e81b7a05d3c6e2f19a8b4d7c0e5f3a2b1c9d8e7f6a5";
  const [typed, setTyped] = useState(0);
  useEffect(() => {
    const t = setInterval(() => setTyped((n) => (n >= hash.length ? 0 : n + 1)), 70);
    return () => clearInterval(t);
  }, []);
  const chips = [
    { icon: ShieldCheck, text: "JWT verified", cls: "-left-6 top-8", delay: 0.9 },
    { icon: GitBranch, text: "Hash chain intact", cls: "-right-8 top-28", delay: 1.1 },
    { icon: Zap, text: "Circuit breaker CLOSED", cls: "-left-10 bottom-16", delay: 1.3 },
  ];
  return (
    <motion.div initial={{ opacity: 0, y: 40, rotate: 2 }} animate={{ opacity: 1, y: 0, rotate: 0 }} transition={{ duration: 0.9, delay: 0.3, ease: [0.16, 1, 0.3, 1] }}
      className="relative mx-auto w-full max-w-md">
      <motion.div animate={{ y: [0, -10, 0] }} transition={{ duration: 6, repeat: Infinity, ease: "easeInOut" }}
        className="rounded-3xl border border-white/10 bg-white/[0.06] p-6 shadow-2xl shadow-brand-900/40 backdrop-blur-xl">
        <div className="mb-5 flex items-center justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-widest text-slate-400">Live election</p>
            <p className="text-lg font-bold text-white">Student Council 2026</p>
          </div>
          <Badge tone="green" pulse>ACTIVE</Badge>
        </div>
        <div className="space-y-4">
          {cands.map(([n, p, pct], i) => (
            <div key={n}>
              <div className="mb-1.5 flex justify-between text-sm">
                <span className="font-semibold text-white">{n} <span className="font-normal text-slate-400">· {p}</span></span>
                <span className="text-slate-300">{pct}%</span>
              </div>
              <div className="h-2.5 overflow-hidden rounded-full bg-white/10">
                <motion.div initial={{ width: 0 }} animate={{ width: `${pct}%` }} transition={{ duration: 1.4, delay: 0.6 + i * 0.2, ease: [0.16, 1, 0.3, 1] }}
                  className="h-full rounded-full bg-gradient-to-r from-brand-500 via-sky-400 to-emerald-400" />
              </div>
            </div>
          ))}
        </div>
        <div className="mt-6 rounded-xl border border-white/10 bg-ink-950/60 p-3.5">
          <p className="mb-1 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-widest text-emerald-400"><Fingerprint className="h-3.5 w-3.5" /> Vote receipt · SHA-256</p>
          <p className="font-mono text-xs text-slate-300 break-all">{hash.slice(0, typed)}<span className="animate-pulse text-emerald-400">▍</span></p>
        </div>
      </motion.div>
      {chips.map(({ icon: Icon, text, cls, delay }) => (
        <motion.div key={text} initial={{ opacity: 0, scale: 0.8 }} animate={{ opacity: 1, scale: 1, y: [0, -6, 0] }}
          transition={{ opacity: { delay }, scale: { delay, type: "spring" }, y: { delay, duration: 4, repeat: Infinity, ease: "easeInOut" } }}
          className={`absolute hidden items-center gap-2 rounded-xl border border-white/10 bg-ink-800/90 px-3 py-2 text-xs font-semibold text-white shadow-xl backdrop-blur sm:flex ${cls}`}>
          <Icon className="h-4 w-4 text-emerald-400" /> {text}
        </motion.div>
      ))}
    </motion.div>
  );
}

function Hero() {
  const { scrollY } = useScroll();
  const y1 = useTransform(scrollY, [0, 600], [0, 120]);
  const y2 = useTransform(scrollY, [0, 600], [0, -80]);
  return (
    <section className="relative overflow-hidden bg-ink-950 pb-24 pt-36 text-white">
      <div className="absolute inset-0 bg-grid bg-[size:48px_48px] [mask-image:radial-gradient(ellipse_at_center,black_30%,transparent_75%)]" />
      <motion.div style={{ y: y1 }} className="absolute -left-40 -top-40 h-[520px] w-[520px] rounded-full bg-brand-600/30 blur-[120px]" />
      <motion.div style={{ y: y2 }} className="absolute -right-32 top-20 h-[460px] w-[460px] rounded-full bg-emerald-500/20 blur-[120px]" />
      <motion.div animate={{ scale: [1, 1.15, 1], opacity: [0.4, 0.7, 0.4] }} transition={{ duration: 8, repeat: Infinity }}
        className="absolute bottom-0 left-1/3 h-72 w-72 rounded-full bg-sky-500/20 blur-[100px]" />

      <div className="relative mx-auto grid max-w-7xl items-center gap-16 px-6 lg:grid-cols-2">
        <motion.div variants={stagger} initial="hidden" animate="show">
          <motion.div variants={fadeUp}><LiveStatus /></motion.div>
          <motion.h1 variants={fadeUp} className="mt-6 text-5xl font-extrabold leading-[1.05] tracking-tight sm:text-6xl">
            Elections that are<br /><RotatingWord /> by design.
          </motion.h1>
          <motion.p variants={fadeUp} className="mt-6 max-w-xl text-lg leading-relaxed text-slate-300">
            CivicVote runs every election on independent microservices: identity, elections, ballots and results.
            Each ballot is sealed into a SHA-256 hash chain, so any tampering is detected instantly.
          </motion.p>
          <motion.div variants={fadeUp} className="mt-9 flex flex-wrap gap-3">
            <Link to="/register"><Button size="lg" icon={Sparkles}>Create free account</Button></Link>
            <Link to="/login"><Button size="lg" variant="light" icon={KeyRound}>Sign in with code or password</Button></Link>
          </motion.div>
          <motion.div variants={fadeUp} className="mt-10 flex flex-wrap gap-x-6 gap-y-2 text-sm text-slate-400">
            {["One voter, one vote", "Passwordless OTP sign-in", "Live audit ledger"].map((t) => (
              <span key={t} className="flex items-center gap-1.5"><CheckCircle2 className="h-4 w-4 text-emerald-400" /> {t}</span>
            ))}
          </motion.div>
        </motion.div>
        <HeroVisual />
      </div>
    </section>
  );
}

function TechStrip() {
  const items = ["Spring Boot 3", "Spring Cloud Gateway", "Netflix Eureka", "OpenFeign + Resilience4j", "PostgreSQL", "JWT · OTP", "React 18"];
  return (
    <div className="border-y border-slate-200 bg-white py-6 dark:border-white/10 dark:bg-ink-900">
      <div className="relative mx-auto max-w-7xl overflow-hidden px-6">
        <motion.div animate={{ x: ["0%", "-50%"] }} transition={{ duration: 28, repeat: Infinity, ease: "linear" }} className="flex w-max gap-12">
          {[...items, ...items].map((t, i) => (
            <span key={i} className="whitespace-nowrap text-sm font-semibold uppercase tracking-widest text-slate-400">{t}</span>
          ))}
        </motion.div>
      </div>
    </div>
  );
}

function Section({ id, eyebrow, title, subtitle, children, dark }) {
  return (
    <section id={id} className={`py-24 ${dark ? "bg-ink-950 text-white" : "bg-slate-50 dark:bg-ink-950"}`}>
      <div className="mx-auto max-w-7xl px-6">
        <motion.div initial={{ opacity: 0, y: 20 }} whileInView={{ opacity: 1, y: 0 }} viewport={{ once: true, margin: "-80px" }} className="mx-auto mb-14 max-w-2xl text-center">
          <p className="text-xs font-bold uppercase tracking-[0.2em] text-brand-500">{eyebrow}</p>
          <h2 className="mt-3 text-3xl font-extrabold tracking-tight sm:text-4xl">{title}</h2>
          {subtitle && <p className={`mt-4 text-base ${dark ? "text-slate-400" : "text-slate-500 dark:text-slate-400"}`}>{subtitle}</p>}
        </motion.div>
        {children}
      </div>
    </section>
  );
}

function Stats() {
  const stats = [[6, "", "Independent microservices"], [160, "+", "Automated tests"], [100, "%", "Ballots hash-verified"], [15, " min", "Access-token lifetime"]];
  return (
    <div className="bg-white py-16 dark:bg-ink-900">
      <div className="mx-auto grid max-w-6xl grid-cols-2 gap-8 px-6 md:grid-cols-4">
        {stats.map(([v, s, l]) => (
          <motion.div key={l} initial={{ opacity: 0, y: 20 }} whileInView={{ opacity: 1, y: 0 }} viewport={{ once: true }} className="text-center">
            <AnimatedNumber value={v} suffix={s} className="block bg-gradient-to-r from-brand-600 to-emerald-500 bg-clip-text text-4xl font-extrabold text-transparent" />
            <p className="mt-2 text-sm text-slate-500">{l}</p>
          </motion.div>
        ))}
      </div>
    </div>
  );
}

const FEATURES = [
  [Fingerprint, "Tamper-evident ledger", "Every ballot stores the hash of the previous one. Editing or deleting any vote breaks the chain, and the audit pinpoints it."],
  [KeyRound, "Password or one-time code", "Sign in with a password or a 6-digit code. Codes are hashed, expire in 5 minutes and lock after 5 wrong tries."],
  [ShieldCheck, "Zero-trust security", "JWTs are verified at the gateway and again in every service. Roles are enforced with @PreAuthorize, and forged headers are stripped."],
  [Network, "Service discovery", "Services register with Eureka. The gateway load-balances across healthy instances and opens a circuit breaker on failure."],
  [Database, "Database per service", "Separate PostgreSQL schemas with constraints, optimistic locking and atomic upserts, so concurrent votes are never lost."],
  [Radar, "Live observability", "Correlation IDs flow through every call, instance health is visible live, and an admin console verifies the rubric live."],
];

function Features() {
  return (
    <Section id="features" eyebrow="Platform" title="Everything an election needs — and nothing it shouldn't trust"
      subtitle="Built as independent Spring Boot microservices behind a secure API gateway.">
      <motion.div variants={stagger} initial="hidden" whileInView="show" viewport={{ once: true, margin: "-60px" }} className="grid gap-5 md:grid-cols-2 lg:grid-cols-3">
        {FEATURES.map(([Icon, t, d]) => (
          <motion.div key={t} variants={fadeUp} whileHover={{ y: -6 }}
            className="group card relative overflow-hidden p-6 transition-shadow hover:shadow-xl">
            <div className="absolute -right-10 -top-10 h-32 w-32 rounded-full bg-brand-500/10 blur-2xl transition group-hover:bg-brand-500/20" />
            <div className="mb-4 inline-flex rounded-xl bg-gradient-to-br from-brand-500 to-indigo-600 p-3 text-white shadow-lg shadow-brand-600/30 transition group-hover:scale-110">
              <Icon className="h-5 w-5" />
            </div>
            <h3 className="text-lg font-bold">{t}</h3>
            <p className="mt-2 text-sm leading-relaxed text-slate-500 dark:text-slate-400">{d}</p>
          </motion.div>
        ))}
      </motion.div>
    </Section>
  );
}

function HowItWorks() {
  const steps = [
    [Lock, "Sign in", "Password or one-time code. You receive a short-lived access token and a refresh token."],
    [Vote, "Cast your ballot", "The Voting Service checks the election is active and the candidate is valid, then seals your vote."],
    [ScrollText, "Get a receipt", "Your ballot's SHA-256 hash is your receipt. Only an anonymous tally reaches the Result Service."],
    [BadgeCheck, "Audit anytime", "Admins re-verify the whole hash chain. Results are published to voters when the election closes."],
  ];
  return (
    <Section id="how" eyebrow="Workflow" title="From sign-in to verified result in four steps">
      <div className="relative grid gap-8 md:grid-cols-4">
        <motion.div initial={{ scaleX: 0 }} whileInView={{ scaleX: 1 }} viewport={{ once: true }} transition={{ duration: 1.2, ease: "easeInOut" }}
          className="absolute left-0 right-0 top-7 hidden h-0.5 origin-left bg-gradient-to-r from-brand-500 via-sky-400 to-emerald-400 md:block" />
        {steps.map(([Icon, t, d], i) => (
          <motion.div key={t} initial={{ opacity: 0, y: 24 }} whileInView={{ opacity: 1, y: 0 }} viewport={{ once: true }} transition={{ delay: 0.2 + i * 0.15 }} className="relative text-center">
            <div className="relative z-10 mx-auto mb-5 grid h-14 w-14 place-items-center rounded-2xl bg-white text-brand-600 shadow-glow ring-4 ring-slate-50 dark:bg-ink-800 dark:ring-ink-950">
              <Icon className="h-6 w-6" />
            </div>
            <p className="text-xs font-bold text-brand-500">STEP {i + 1}</p>
            <h3 className="mt-1 font-bold">{t}</h3>
            <p className="mt-2 text-sm text-slate-500 dark:text-slate-400">{d}</p>
          </motion.div>
        ))}
      </div>
    </Section>
  );
}

function Architecture() {
  const services = [["Auth", "users · JWT · OTP", Lock], ["Election", "elections · candidates", Layers], ["Voting", "ballots · hash chain", Vote], ["Result", "atomic tallies", Boxes]];
  return (
    <Section id="architecture" dark eyebrow="Architecture" title="Six services. One gateway. Zero single points of trust."
      subtitle="Each service owns its database and is found through Eureka, and inter-service calls are protected by circuit breakers.">
      <div className="relative mx-auto max-w-4xl">
        <svg className="pointer-events-none absolute inset-0 h-full w-full" preserveAspectRatio="none" viewBox="0 0 100 100">
          {[12.5, 37.5, 62.5, 87.5].map((x) => (
            <path key={x} d={`M50 30 C 50 45, ${x} 45, ${x} 58`} fill="none" stroke="url(#lg)" strokeWidth="0.35" strokeDasharray="2 2" className="animate-dash" vectorEffect="non-scaling-stroke" />
          ))}
          <defs><linearGradient id="lg" x1="0" x2="0" y1="0" y2="1"><stop stopColor="#6366f1" /><stop offset="1" stopColor="#10b981" /></linearGradient></defs>
        </svg>
        <div className="relative grid gap-10">
          <div className="flex justify-center gap-4">
            <motion.div initial={{ opacity: 0, scale: 0.9 }} whileInView={{ opacity: 1, scale: 1 }} viewport={{ once: true }}
              className="rounded-2xl border border-brand-400/40 bg-brand-500/10 px-6 py-4 text-center shadow-glow backdrop-blur">
              <Server className="mx-auto mb-1 h-5 w-5 text-brand-300" />
              <p className="font-bold">API Gateway</p><p className="text-xs text-slate-400">JWT · routing · load balancing · circuit breaker</p>
            </motion.div>
            <motion.div initial={{ opacity: 0, scale: 0.9 }} whileInView={{ opacity: 1, scale: 1 }} viewport={{ once: true }} transition={{ delay: 0.1 }}
              className="hidden rounded-2xl border border-white/10 bg-white/5 px-6 py-4 text-center backdrop-blur sm:block">
              <Radar className="mx-auto mb-1 h-5 w-5 text-emerald-300" />
              <p className="font-bold">Eureka</p><p className="text-xs text-slate-400">service registry</p>
            </motion.div>
          </div>
          <motion.div variants={stagger} initial="hidden" whileInView="show" viewport={{ once: true }} className="grid grid-cols-2 gap-4 md:grid-cols-4">
            {services.map(([n, d, Icon]) => (
              <motion.div key={n} variants={fadeUp} whileHover={{ y: -4, borderColor: "rgba(99,102,241,.6)" }}
                className="rounded-2xl border border-white/10 bg-white/5 p-4 text-center backdrop-blur">
                <Icon className="mx-auto mb-2 h-5 w-5 text-sky-300" />
                <p className="font-bold">{n} Service</p><p className="text-xs text-slate-400">{d}</p>
                <p className="mt-3 rounded-lg bg-ink-950/60 px-2 py-1 font-mono text-[10px] text-emerald-300">civicvote_{n.toLowerCase()}</p>
              </motion.div>
            ))}
          </motion.div>
        </div>
      </div>
    </Section>
  );
}

function SecuritySection() {
  const items = [
    "Access tokens (15 min) and refresh tokens (7 days), rotated on every refresh",
    "Expired tokens return TOKEN_EXPIRED and are renewed transparently",
    "OTP codes: hashed, single-use, 5-minute expiry, brute-force lock",
    "Public sign-up can never create an admin",
    "Internal tally endpoint is only reachable with a service key",
    "Admins administer, voters vote: separation of duties",
  ];
  return (
    <Section id="security" eyebrow="Security" title="Defence in depth, verified by 160+ tests">
      <div className="mx-auto grid max-w-4xl gap-3 sm:grid-cols-2">
        {items.map((t, i) => (
          <motion.div key={t} initial={{ opacity: 0, x: i % 2 ? 20 : -20 }} whileInView={{ opacity: 1, x: 0 }} viewport={{ once: true }} transition={{ delay: i * 0.06 }}
            className="card flex items-start gap-3 p-4">
            <ShieldCheck className="mt-0.5 h-5 w-5 shrink-0 text-emerald-500" /><p className="text-sm">{t}</p>
          </motion.div>
        ))}
      </div>
    </Section>
  );
}

function Cta() {
  return (
    <section className="bg-slate-50 px-6 pb-24 dark:bg-ink-950">
      <motion.div initial={{ opacity: 0, y: 30 }} whileInView={{ opacity: 1, y: 0 }} viewport={{ once: true }}
        className="relative mx-auto max-w-5xl overflow-hidden rounded-3xl bg-gradient-to-br from-brand-600 via-indigo-600 to-ink-900 p-12 text-center text-white shadow-2xl">
        <motion.div animate={{ rotate: 360 }} transition={{ duration: 40, repeat: Infinity, ease: "linear" }}
          className="absolute -right-20 -top-20 h-72 w-72 rounded-full border-[40px] border-white/5" />
        <h2 className="relative text-3xl font-extrabold sm:text-4xl">Ready to run a verifiable election?</h2>
        <p className="relative mx-auto mt-3 max-w-xl text-brand-100">Create an account in seconds, or sign in as the demo administrator to explore every feature.</p>
        <div className="relative mt-8 flex flex-wrap justify-center gap-3">
          <Link to="/register"><Button size="lg" variant="light" icon={ArrowRight}>Get started</Button></Link>
          <Link to="/login"><Button size="lg" className="border border-white/30 bg-white/10 shadow-none backdrop-blur">Sign in</Button></Link>
        </div>
      </motion.div>
    </section>
  );
}

export default function Landing() {
  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
      <Navbar />
      <Hero />
      <TechStrip />
      <Stats />
      <Features />
      <HowItWorks />
      <Architecture />
      <SecuritySection />
      <Cta />
      <footer className="border-t border-slate-200 bg-white py-8 text-center text-sm text-slate-500 dark:border-white/10 dark:bg-ink-900">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-4 px-6">
          <Logo />
          <p>CivicVote · SOA & Microservices project · KL University</p>
          <a href="/console.html" className="font-medium text-brand-600 hover:underline">Technical console →</a>
        </div>
      </footer>
    </motion.div>
  );
}
