/**
 * Single HTTP client for the whole UI. Every call goes through the API Gateway (same origin).
 * - unwraps the platform's ApiResponse envelope {success,status,message,data,errors,code}
 * - attaches the access token; on 401 TOKEN_EXPIRED it refreshes once with the refresh token and retries
 * - captures X-Correlation-Id / X-Served-By for the developer panel
 */
const SESSION_KEY = "cv.session";
const listeners = new Set();
const logListeners = new Set();
export const requestLog = [];

const storage = {
  get(k) { try { return JSON.parse(localStorage.getItem(k)); } catch { return null; } },
  set(k, v) { try { v == null ? localStorage.removeItem(k) : localStorage.setItem(k, JSON.stringify(v)); } catch { /* private mode */ } },
};

let session = storage.get(SESSION_KEY);

export function getSession() { return session; }
export function setSession(next) {
  session = next;
  storage.set(SESSION_KEY, next);
  listeners.forEach((fn) => fn(next));
}
export function onSessionChange(fn) { listeners.add(fn); return () => listeners.delete(fn); }
export function onRequestLog(fn) { logListeners.add(fn); return () => logListeners.delete(fn); }

export function sessionFromAuth(d) {
  return { token: d.token, refreshToken: d.refreshToken, userId: d.userId, username: d.username, email: d.email, role: d.role };
}

let refreshing = null;
async function refreshTokens() {
  if (!session?.refreshToken) return false;
  refreshing ??= api("POST", "/auth/refresh", { refreshToken: session.refreshToken }, { token: null, noRefresh: true })
    .then((r) => { if (r.ok) setSession(sessionFromAuth(r.data)); else setSession(null); return r.ok; })
    .finally(() => { refreshing = null; });
  return refreshing;
}

export async function api(method, path, body, opts = {}) {
  const headers = { Accept: "application/json" };
  const token = "token" in opts ? opts.token : session?.token;
  if (token) headers.Authorization = `Bearer ${token}`;
  let payload;
  if (body !== undefined) {
    headers["Content-Type"] = opts.contentType || "application/json";
    payload = typeof body === "string" ? body : JSON.stringify(body);
  }
  Object.assign(headers, opts.headers || {});
  const t0 = performance.now();
  let r;
  try {
    const res = await fetch(path, { method, headers, body: payload });
    const text = await res.text();
    let json = null;
    try { json = text ? JSON.parse(text) : null; } catch { json = null; }
    r = {
      ok: res.ok, status: res.status, body: json ?? text, data: json?.data, code: json?.code, errors: json?.errors,
      message: json?.message || (res.status === 204 ? "Done" : res.statusText),
      location: res.headers.get("Location"), corr: res.headers.get("X-Correlation-Id"),
      servedBy: res.headers.get("X-Served-By"), www: res.headers.get("WWW-Authenticate"),
      ms: Math.round(performance.now() - t0),
    };
  } catch (e) {
    r = { ok: false, status: 0, message: "Cannot reach the server — is the platform running? (./start-all.sh)", ms: Math.round(performance.now() - t0) };
  }
  if (!opts.silent) {
    requestLog.unshift({ id: crypto.randomUUID?.() ?? String(Math.random()), method, path, at: new Date(), payload, ...r });
    if (requestLog.length > 150) requestLog.pop();
    logListeners.forEach((fn) => fn(requestLog));
  }
  if (r.status === 401 && r.code === "TOKEN_EXPIRED" && !("token" in opts) && !opts.noRefresh) {
    if (await refreshTokens()) return api(method, path, body, { ...opts, noRefresh: true });
  }
  return r;
}

export const http = {
  get: (p, o) => api("GET", p, undefined, o),
  post: (p, b, o) => api("POST", p, b, o),
  put: (p, b, o) => api("PUT", p, b, o),
  patch: (p, b, o) => api("PATCH", p, b, o),
  del: (p, o) => api("DELETE", p, undefined, o),
};

/** Human-readable error text including field errors. */
export function errorText(r) {
  let msg = r.message || `HTTP ${r.status}`;
  if (r.errors) msg += " — " + Object.entries(r.errors).map(([k, v]) => `${k}: ${v}`).join("; ");
  return msg;
}

export function jwtPayload(token) {
  try { return JSON.parse(atob(token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/"))); } catch { return {}; }
}
