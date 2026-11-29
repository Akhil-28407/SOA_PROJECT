import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { http, getSession, setSession, onSessionChange, sessionFromAuth } from "./api";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [session, setLocal] = useState(getSession());
  useEffect(() => onSessionChange(setLocal), []);

  const finish = (r) => { if (r.ok) setSession(sessionFromAuth(r.data)); return r; };

  const loginWithPassword = useCallback(async (email, password) => finish(await http.post("/auth/login", { email, password }, { token: null })), []);
  const register = useCallback(async (form) => finish(await http.post("/auth/register", form, { token: null })), []);
  const requestOtp = useCallback((email) => http.post("/auth/otp/request", { email }, { token: null }), []);
  const verifyOtp = useCallback(async (email, code) => finish(await http.post("/auth/otp/verify", { email, code }, { token: null })), []);
  const logout = useCallback(() => setSession(null), []);

  const value = useMemo(() => ({
    session, user: session, isAuthenticated: !!session, isAdmin: session?.role === "ADMIN",
    loginWithPassword, register, requestOtp, verifyOtp, logout,
  }), [session, loginWithPassword, register, requestOtp, verifyOtp, logout]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export const useAuth = () => useContext(AuthContext);
