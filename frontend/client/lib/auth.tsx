import { createContext, ReactNode, useCallback, useContext, useState } from "react";
import { api, getStoredToken, setStoredToken } from "./api";
import type { User } from "./types";

const USER_KEY = "krikbuzz_user";

function loadStoredUser(): User | null {
  try {
    const token = getStoredToken();
    const raw = localStorage.getItem(USER_KEY);
    if (!token || !raw) return null;
    return JSON.parse(raw) as User;
  } catch {
    return null;
  }
}

function saveStoredUser(user: User | null) {
  try {
    if (user) localStorage.setItem(USER_KEY, JSON.stringify(user));
    else localStorage.removeItem(USER_KEY);
  } catch {
    // ignore storage errors
  }
}

interface AuthContextValue {
  user: User | null;
  login: (email: string, password: string) => Promise<void>;
  signup: (name: string, email: string, password: string) => Promise<void>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(loadStoredUser);

  const login = useCallback(async (email: string, password: string) => {
    const res = await api.login(email, password);
    setStoredToken(res.token);
    saveStoredUser(res.user);
    setUser(res.user);
  }, []);

  const signup = useCallback(async (name: string, email: string, password: string) => {
    const res = await api.signup(name, email, password);
    setStoredToken(res.token);
    saveStoredUser(res.user);
    setUser(res.user);
  }, []);

  const logout = useCallback(() => {
    setStoredToken(null);
    saveStoredUser(null);
    setUser(null);
  }, []);

  return (
    <AuthContext.Provider value={{ user, login, signup, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): User | null {
  return useContext(AuthContext)?.user ?? null;
}

export function useAuthActions(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuthActions must be used inside AuthProvider");
  return ctx;
}
