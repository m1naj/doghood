"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react";
import {
  ApiError,
  api,
  type AuthResponse,
  type OwnerProfile,
  type RegisterResponse,
} from "@/lib/api";

type AuthContextValue = {
  token: string | null;
  profile: OwnerProfile | null;
  signIn: (email: string, password: string) => Promise<AuthResponse>;
  signUp: (email: string, password: string) => Promise<RegisterResponse>;
  verifyEmail: (verificationToken: string) => Promise<AuthResponse>;
  signOut: () => Promise<void>;
  refreshProfile: () => Promise<OwnerProfile>;
  completeOnboarding: (cityId: string, locale: string) => Promise<OwnerProfile>;
  changeCity: (cityId: string) => Promise<OwnerProfile>;
  deleteAccount: (password: string, confirmation: string) => Promise<void>;
};

const AuthContext = createContext<AuthContextValue | null>(null);

/** Session-scoped bearer token: survives reload/navigation in the tab, clears on tab close. */
export const SESSION_TOKEN_KEY = "doghood-session-token";

function readSessionToken(): string | null {
  try {
    const value = window.sessionStorage.getItem(SESSION_TOKEN_KEY);
    return value && value.trim().length > 0 ? value : null;
  } catch {
    return null;
  }
}

function writeSessionToken(token: string): void {
  try {
    window.sessionStorage.setItem(SESSION_TOKEN_KEY, token);
  } catch {
    // Storage may be unavailable (private mode); the in-memory session still works.
  }
}

function clearSessionToken(): void {
  try {
    window.sessionStorage.removeItem(SESSION_TOKEN_KEY);
  } catch {
    // Ignore storage failures.
  }
}

function unauthenticated(): ApiError {
  return new ApiError(0, "unauthenticated", "Войдите в аккаунт");
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(null);
  const [profile, setProfile] = useState<OwnerProfile | null>(null);

  const setSession = useCallback((response: AuthResponse) => {
    writeSessionToken(response.token);
    setToken(response.token);
    setProfile(response.profile);
  }, []);

  // Restore the tab session after a reload or hard navigation and validate it
  // against /api/v1/me (expired/revoked tokens are discarded silently).
  useEffect(() => {
    let cancelled = false;
    const saved = readSessionToken();
    if (!saved) return;
    api
      .getMe(saved)
      .then((restoredProfile) => {
        if (cancelled || readSessionToken() !== saved) return;
        setToken(saved);
        setProfile(restoredProfile);
      })
      .catch(() => {
        if (!cancelled && readSessionToken() === saved) {
          clearSessionToken();
        }
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const signIn = useCallback(async (email: string, password: string) => {
    const response = await api.login(email, password);
    setSession(response);
    return response;
  }, [setSession]);

  const signUp = useCallback(async (email: string, password: string) => {
    // Registration does not start a session until email is confirmed.
    return api.register(email, password);
  }, []);

  const verifyEmail = useCallback(async (verificationToken: string) => {
    const response = await api.verifyEmail(verificationToken);
    setSession(response);
    return response;
  }, [setSession]);

  const signOut = useCallback(async () => {
    if (token) {
      await api.logout(token).catch(() => undefined);
    }
    clearSessionToken();
    setToken(null);
    setProfile(null);
  }, [token]);

  const refreshProfile = useCallback(async () => {
    if (!token) throw unauthenticated();
    const next = await api.getMe(token);
    setProfile(next);
    return next;
  }, [token]);

  const completeOnboarding = useCallback(async (cityId: string, locale: string) => {
    if (!token) throw unauthenticated();
    const next = await api.completeOnboarding(token, cityId, locale);
    setProfile(next);
    return next;
  }, [token]);

  const changeCity = useCallback(async (cityId: string) => {
    if (!token) throw unauthenticated();
    const next = await api.changeCity(token, cityId);
    setProfile(next);
    return next;
  }, [token]);

  const deleteAccount = useCallback(async (password: string, confirmation: string) => {
    if (!token) throw unauthenticated();
    await api.deleteAccount(token, password, confirmation);
    // The server has already revoked all sessions; drop the local session too.
    clearSessionToken();
    setToken(null);
    setProfile(null);
  }, [token]);

  const value = useMemo<AuthContextValue>(() => ({
    token,
    profile,
    signIn,
    signUp,
    verifyEmail,
    signOut,
    refreshProfile,
    completeOnboarding,
    changeCity,
    deleteAccount,
  }), [token, profile, signIn, signUp, verifyEmail, signOut, refreshProfile, completeOnboarding, changeCity, deleteAccount]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext);
  if (!value) throw new Error("useAuth must be used inside AuthProvider");
  return value;
}
