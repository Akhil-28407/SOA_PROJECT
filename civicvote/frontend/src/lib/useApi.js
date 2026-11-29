import { useCallback, useEffect, useRef, useState } from "react";
import { http } from "./api";

/** Load a GET endpoint; returns { data, res, loading, reload }. */
export function useApi(path, { deps = [], skip = false } = {}) {
  const [state, setState] = useState({ data: null, res: null, loading: !skip });
  const alive = useRef(true);
  const load = useCallback(async () => {
    if (skip || !path) return;
    setState((s) => ({ ...s, loading: true }));
    const r = await http.get(path);
    if (alive.current) setState({ data: r.ok ? r.data : null, res: r, loading: false });
    return r;
  }, [path, skip]);
  useEffect(() => { alive.current = true; load(); return () => { alive.current = false; }; }, [load, ...deps]); // eslint-disable-line
  return { ...state, reload: load };
}
