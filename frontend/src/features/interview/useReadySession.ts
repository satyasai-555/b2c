import { useEffect, useState } from "react";
import { InterviewApiError, interviewApiClient } from "../../services/interviewApiClient";
import { verifiedSession } from "./readySession";
import type { InterviewSessionResponse } from "./types/interviewSession";

export function safeInterviewError(error: unknown): string {
    return error instanceof InterviewApiError ? error.message : "Unable to verify the interview response. Check the session status.";
}

/** Owner-scoped GET only. A reload never starts or resumes an interview. */
export function useReadySession(id: string) {
    const [version, setVersion] = useState(0);
    const [session, setSession] = useState<InterviewSessionResponse | null>(null);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState("");
    function reload() {
        setLoading(true); setSession(null); setError(""); setVersion(v => v + 1);
    }
    useEffect(() => {
        const controller = new AbortController();
        void (async () => {
            try {
                const result = verifiedSession(await interviewApiClient.getSession(id, controller.signal), id);
                if (!controller.signal.aborted) setSession(result);
            } catch (cause) {
                if (!controller.signal.aborted) setError(safeInterviewError(cause));
            } finally {
                if (!controller.signal.aborted) setLoading(false);
            }
        })();
        return () => controller.abort();
    }, [id, version]);
    return { session, loading, error, reload };
}
