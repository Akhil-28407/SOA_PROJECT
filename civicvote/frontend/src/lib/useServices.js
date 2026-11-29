import { useEffect, useState } from "react";
import { http } from "./api";

export const SERVICES = ["API-GATEWAY", "AUTH-SERVICE", "ELECTION-SERVICE", "VOTING-SERVICE", "RESULT-SERVICE"];

/** Live service registry from the gateway (/system/services, public). */
export function useServices(intervalMs = 5000) {
  const [state, setState] = useState({ services: [], up: 0, loading: true, error: null });
  useEffect(() => {
    let alive = true;
    const load = async () => {
      const r = await http.get("/system/services", { silent: true, token: null });
      if (!alive) return;
      if (!r.ok) { setState((s) => ({ ...s, loading: false, error: r.message })); return; }
      const services = r.data || [];
      const up = SERVICES.filter((id) => services.some((s) => s.serviceId === id && s.instances.some((i) => i.health === "UP"))).length;
      setState({ services, up, loading: false, error: null });
    };
    load();
    const t = setInterval(load, intervalMs);
    return () => { alive = false; clearInterval(t); };
  }, [intervalMs]);
  return state;
}
