import { useCallback, useEffect, useRef, useState } from "react";
import { Link, useLocation } from "react-router";
import InterviewHeader from "../../components/layout/InterviewHeader";
import { useKeycloak } from "../../components/auth/KeycloakProvider";
import InterviewNavigationGuard from "./safety/InterviewNavigationGuard";
import { interviewApiClient } from "../../services/interviewApiClient";
import { readSessionId, sessionUrl } from "./readySession";
import { safeInterviewError } from "./useReadySession";
import { evaluationAction, generateEvaluation, readEvaluation } from "./interviewCompletion";
import InterviewReportPage from "../report/InterviewReportPage";
import { buildReportModel } from "../report/interviewReportModel";
import type { InterviewEvaluationResponse } from "./types/interviewEvaluation";

const primary = "rounded-xl bg-[#534db6] px-5 py-3 font-semibold text-white disabled:opacity-40";
const secondary = "rounded-xl border border-indigo-200 px-5 py-3 font-semibold text-[#262665] disabled:opacity-40";
export default function InterviewEvaluationPage() {
    const location = useLocation();
    const auth = useKeycloak();
    const id = readSessionId(location.search);
    const subject = auth.authenticated ? auth.subject : undefined;
    if (!id || !auth.ready || !subject) return <main className="wrap py-16"><h1 className="heading">Interview evaluation</h1><p role="status">{!id ? "A valid interview session ID is required." : !auth.ready ? "Checking authentication…" : "Sign in with your candidate account to continue."}</p><Link to="/">Return home</Link></main>;
    return <Evaluation key={`${subject}:${id}`} id={id} subject={subject} />;
}
function Evaluation({ id, subject }: { id: string; subject: string }) {
    const [value, setValue] = useState<InterviewEvaluationResponse | null>(null);
    const [busy, setBusy] = useState<"read" | "generate" | null>("read");
    const [error, setError] = useState("");
    const request = useRef<AbortController | null>(null);
    const automaticGeneration = useRef(false);
    const check = useCallback(async () => {
        if (request.current) return;
        const c = new AbortController(); request.current = c; setBusy("read"); setError(""); setValue(null);
        try {
            const result = await readEvaluation(interviewApiClient, id, c.signal);
            if (!c.signal.aborted) setValue(result);
        } catch (cause) { if (!c.signal.aborted) setError(safeInterviewError(cause)); }
        finally { if (request.current === c) { request.current = null; setBusy(null); } }
    }, [id]);
    useEffect(() => {
        void check();
        return () => { const c = request.current; request.current = null; c?.abort(); };
    }, [check]);
    async function generate() {
        if (!value || !evaluationAction(value) || busy || request.current) return;
        const c = new AbortController(); request.current = c; setBusy("generate"); setError(""); setValue(null);
        try {
            const result = await generateEvaluation(interviewApiClient, value, id, c.signal);
            if (!c.signal.aborted) setValue(result);
        } catch (cause) {
            if (!c.signal.aborted) setError(`${safeInterviewError(cause)} Check evaluation status before taking another action.`);
        } finally { if (request.current === c) { request.current = null; setBusy(null); } }
    }
    useEffect(() => {
        if (value?.session.status === "COMPLETED" && value.session.interviewEvaluationStatus === "NOT_STARTED"
            && !busy && !error && !automaticGeneration.current) {
            automaticGeneration.current = true;
            void generate();
        }
    }, [value, busy, error]);
    const action = evaluationAction(value);
    const status = value?.session.interviewEvaluationStatus;
    const completed = value?.session.status === "COMPLETED";
    if (value?.report) return <InterviewReportPage model={buildReportModel(value, id)} subject={subject} />;
    return <div className="min-h-screen bg-[#f8faff] text-[#202052]"><InterviewNavigationGuard active={busy === "generate"} /><InterviewHeader /><main className="wrap py-12">
        <section className="mx-auto max-w-3xl space-y-5 rounded-2xl border border-indigo-100 bg-white p-6 shadow-sm sm:p-10" aria-busy={busy !== null}>
            <p className="text-xs font-bold uppercase tracking-widest text-brand">Interview feedback</p>
            <h1 className="text-3xl font-bold">Interview evaluation</h1>
            {busy && <div role="status" className="rounded-xl bg-indigo-50 p-5"><span aria-hidden="true" className="mr-3 inline-block size-5 animate-spin rounded-full border-2 border-indigo-200 border-t-[#534db6] align-middle" />{busy === "read" ? "Checking saved evaluation…" : "Preparing your feedback. AI analysis is synchronous; please keep this page open."}</div>}
            {error && <p role="alert" className="rounded-xl bg-red-50 p-4 text-red-800">{error}</p>}
            {value && !completed && <p role="status">{value.session.status === "TERMINATED" ? "This interview was terminated. No evaluation is available." : "Complete the interview before generating an evaluation."}</p>}
            {completed && status === "NOT_STARTED" && <p>Your answers are saved. Generate your evaluation when ready.</p>}
            {completed && status === "PROCESSING" && <p role="status">Evaluation is processing or awaiting recovery. Check status again, or explicitly request recovery of an already saved report. Recovery does not initiate a second AI request for a PROCESSING claim.</p>}
            {completed && status === "FAILED" && <p role="status">The server marked evaluation failed. You may explicitly retry using the existing evaluation API.</p>}
            <div className="flex flex-wrap items-center gap-3">{action && <button type="button" className={primary} disabled={busy !== null} onClick={() => void generate()}>{action}</button>}<button type="button" className={secondary} disabled={busy !== null} onClick={() => void check()}>Check evaluation status</button>{busy !== "generate" && <Link to={sessionUrl(id)} className="font-semibold text-brand underline">Interview status</Link>}</div>
        </section>
    </main></div>;
}
