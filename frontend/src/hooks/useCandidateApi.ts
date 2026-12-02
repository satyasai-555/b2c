import { useCallback, useState } from "react";
import { candidateApi } from "../services/candidateApi";

export function useCandidateApi() {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const run = useCallback(async <T,>(operation: () => Promise<T>) => {
    setLoading(true);
    setError(null);
    try { return await operation(); } catch (cause) { const message = cause instanceof Error ? cause.message : "Request failed"; setError(message); throw cause; } finally { setLoading(false); }
  }, []);
  return { loading, error, requestOtp: (email: string, guestSessionId: string) => run(() => candidateApi.requestOtp(email, guestSessionId)), verifyOtp: (payload: Parameters<typeof candidateApi.verifyOtp>[0]) => run(() => candidateApi.verifyOtp(payload)), createGuest: (guestSessionId: string) => run(() => candidateApi.createGuest(guestSessionId)), getCandidate: () => run(() => candidateApi.getCandidate()), saveAnswers: (payload: Parameters<typeof candidateApi.saveAnswers>[0]) => run(() => candidateApi.saveAnswers(payload)), uploadCv: (payload: Parameters<typeof candidateApi.uploadCv>[0]) => run(() => candidateApi.uploadCv(payload)) };
}
