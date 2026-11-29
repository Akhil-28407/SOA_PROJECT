export const pad = (n) => String(n).padStart(2, "0");
/** Local datetime string for <input type="datetime-local"> and the backend's LocalDateTime. */
export const localISO = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
export const fmtDate = (s) => (s ? new Date(s).toLocaleString([], { dateStyle: "medium", timeStyle: "short" }) : "—");
export const fmtShort = (s) => (s ? new Date(s).toLocaleDateString([], { day: "numeric", month: "short" }) : "—");

export function timeLeft(to) {
  const ms = new Date(to) - Date.now();
  if (ms <= 0) return "ended";
  const d = Math.floor(ms / 864e5), h = Math.floor((ms % 864e5) / 36e5), m = Math.floor((ms % 36e5) / 6e4);
  return d > 0 ? `${d}d ${h}h left` : h > 0 ? `${h}h ${m}m left` : `${m}m left`;
}
export function secondsLeft(expSeconds) { return Math.max(0, Math.round(expSeconds - Date.now() / 1000)); }
export const mmss = (s) => `${Math.floor(s / 60)}:${pad(s % 60)}`;
