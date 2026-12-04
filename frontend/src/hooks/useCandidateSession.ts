import { createContext, createElement, useContext, useEffect, useRef, useState, type ReactNode } from "react";
import { useKeycloak } from "../components/auth/KeycloakProvider";
import { keycloak } from "../services/keycloak";
import { ensureCandidateCv } from "../features/interview/ensureCandidateCv";
import { candidateApi, type Candidate } from "../services/candidateApi";

export type CandidateSessionUser = { email: string; name: string; initials: string; candidateId?: string; currentCvId?: string | null; targetRole?: string | null; minExperience?: number | null; maxExperience?: number | null; token?: string };

export function nameFromEmail(email: string) {
  const localPart = email.split("@")[0]?.replace(/[._-]+/g, " ").trim();
  return localPart?.split(/\s+/).filter(Boolean).map((part) => part.charAt(0).toUpperCase() + part.slice(1)).join(" ") || email;
}

export function initialsFromName(name: string) {
  return name.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]?.toUpperCase()).join("") || "C";
}

function useCandidateSessionState() {
  const keycloakAuth = useKeycloak();
  const userFromKeycloak = (): CandidateSessionUser | null => {
    if (!keycloak.authenticated) return null;
    const parsed = keycloak.tokenParsed as { email?: string; name?: string; preferred_username?: string } | undefined;
    const email = parsed?.email || parsed?.preferred_username;
    if (!email) return null;
    const name = parsed?.name || nameFromEmail(email);
    return { email, name, initials: initialsFromName(name), token: keycloak.token };
  };
  const [user, setUser] = useState<CandidateSessionUser | null>(null);
  const pending = useRef<{ subject: string; request: Promise<Candidate> } | null>(null);
  const [sessionError, setSessionError] = useState<string | null>(null);
  const subject = keycloakAuth.subject;
  useEffect(() => {
    if (!keycloakAuth.ready) return;
    if (!keycloakAuth.authenticated || !subject) {
      pending.current = null;
      // Keep the last resolved candidate in memory while Keycloak is
      // restoring its browser session. Once the provider is ready and the
      // session is actually unauthenticated, clear it so only an explicit
      // authenticated Keycloak session can render the account UI.
      if (keycloakAuth.ready) setUser(null);
      setSessionError(null);
      return;
    }
    const base = userFromKeycloak();
    if (!base) return;
    let active = true;
    if (pending.current?.subject !== subject) {
      setUser(base);
      setSessionError(null);
      // Candidate identity and context are server-owned. A fresh guest ID is
      // only a fallback for first association; an existing Keycloak subject
      // resolves to the same candidate record on every page load.
      const request = candidateApi.syncKeycloakSession(crypto.randomUUID()).then(async ({ candidate }) => {
        // Ignore an obsolete login response after logout or an account switch.
        if (pending.current?.subject !== subject) return candidate;
        const aggregate = await candidateApi.getCandidate();
        return aggregate.candidate;
      });
      pending.current = { subject, request };
    }
    void pending.current.request.then(candidate => {
      if (active) setUser({ ...base, candidateId: candidate.id, currentCvId: candidate.currentCvId, targetRole: candidate.targetRole ?? candidate.role, minExperience: candidate.minExperience, maxExperience: candidate.maxExperience });
    }).catch(error => {
      if (active) setSessionError(error instanceof Error ? error.message : "Unable to load candidate session");
    });
    return () => { active = false; };
  }, [keycloakAuth.authenticated, keycloakAuth.ready, subject]);
  const prepareInterviewCv = async (cvId: string | null, uploadPhase: string, signal: AbortSignal) => {
    const session = pending.current;
    if (!session || session.subject !== subject || !keycloak.authenticated) {
      throw new Error("Wait for your candidate account to load before starting an interview.");
    }
    const candidate = await session.request;
    signal.throwIfAborted();
    if (pending.current !== session || keycloak.tokenParsed?.sub !== session.subject) {
      throw new Error("Your candidate account changed. Reload before starting an interview.");
    }
    const refreshed = await ensureCandidateCv(candidateApi, candidate.id, cvId, uploadPhase, signal);
    signal.throwIfAborted();
    if (pending.current !== session || keycloak.tokenParsed?.sub !== session.subject) {
      throw new Error("Your candidate account changed. Reload before starting an interview.");
    }
    setUser(previous => previous ? { ...previous, currentCvId: refreshed.currentCvId } : previous);
  };
  const saveUser = (nextUser: CandidateSessionUser) => {
    const name = nameFromEmail(nextUser.email);
    const normalized = { ...nextUser, name, initials: initialsFromName(name) };
    setUser(normalized);
    window.dispatchEvent(new Event("welhire-auth-changed"));
  };
  const signIn = (email: string) => {
    const name = nameFromEmail(email);
    const initials = initialsFromName(name);
    const nextUser = { email, name, initials };
    saveUser(nextUser);
    return nextUser;
  };
  const logout = async () => {
    setUser(null);
    pending.current = null;
    window.dispatchEvent(new Event("welhire-auth-changed"));
    if (keycloakAuth.authenticated) await keycloakAuth.logout();
  };
  // Keycloak is the source of truth. Candidate data enriches the session but
  // must never keep the application authenticated after explicit logout.
  const isAuthenticated = keycloakAuth.ready && keycloakAuth.authenticated;
  return { user: isAuthenticated ? user : null, isAuthenticated, saveUser, signIn, logout, sessionError, prepareInterviewCv };
}

const CandidateSessionContext = createContext<ReturnType<typeof useCandidateSessionState> | null>(null);

export function CandidateSessionProvider({ children }: { children: ReactNode }) {
  const session = useCandidateSessionState();
  return createElement(CandidateSessionContext.Provider, { value: session }, children);
}

export function useCandidateSession() {
  const session = useContext(CandidateSessionContext);
  if (!session) throw new Error("useCandidateSession requires CandidateSessionProvider");
  return session;
}
