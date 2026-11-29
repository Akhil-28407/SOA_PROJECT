import { AnimatePresence, motion } from "framer-motion";
import { Navigate, Route, Routes, useLocation } from "react-router-dom";
import { useAuth } from "./lib/auth";
import Landing from "./pages/Landing";
import Login from "./pages/Login";
import Register from "./pages/Register";
import AppShell from "./components/layout/AppShell";
import Dashboard from "./pages/app/Dashboard";
import Elections from "./pages/app/Elections";
import ElectionDetail from "./pages/app/ElectionDetail";
import VoteBooth from "./pages/app/VoteBooth";
import Results from "./pages/app/Results";
import Receipts from "./pages/app/Receipts";
import Profile from "./pages/app/Profile";
import Users from "./pages/admin/Users";
import Audit from "./pages/admin/Audit";
import SystemHealth from "./pages/admin/SystemHealth";
import LiveChecks from "./pages/admin/LiveChecks";

function RequireAuth({ children }) {
  const { isAuthenticated } = useAuth();
  const location = useLocation();
  return isAuthenticated ? children : <Navigate to="/login" replace state={{ from: location.pathname }} />;
}
function RequireAdmin({ children }) {
  const { isAdmin } = useAuth();
  return isAdmin ? children : <Navigate to="/app" replace />;
}

/** Fade/slide transition applied to every page. */
export function Page({ children }) {
  return (
    <motion.div initial={{ opacity: 0, y: 14 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -8 }}
      transition={{ duration: 0.28, ease: [0.16, 1, 0.3, 1] }}>
      {children}
    </motion.div>
  );
}

export default function App() {
  const location = useLocation();
  const top = location.pathname.startsWith("/app") ? "app" : location.pathname;
  return (
    <AnimatePresence mode="wait">
      <Routes location={location} key={top}>
        <Route path="/" element={<Landing />} />
        <Route path="/login" element={<Login />} />
        <Route path="/register" element={<Register />} />
        <Route path="/app" element={<RequireAuth><AppShell /></RequireAuth>}>
          <Route index element={<Dashboard />} />
          <Route path="elections" element={<Elections />} />
          <Route path="elections/:id" element={<ElectionDetail />} />
          <Route path="vote/:id" element={<VoteBooth />} />
          <Route path="results" element={<Results />} />
          <Route path="receipts" element={<Receipts />} />
          <Route path="profile" element={<Profile />} />
          <Route path="admin/users" element={<RequireAdmin><Users /></RequireAdmin>} />
          <Route path="admin/audit" element={<RequireAdmin><Audit /></RequireAdmin>} />
          <Route path="admin/system" element={<RequireAdmin><SystemHealth /></RequireAdmin>} />
          <Route path="admin/checks" element={<RequireAdmin><LiveChecks /></RequireAdmin>} />
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </AnimatePresence>
  );
}
