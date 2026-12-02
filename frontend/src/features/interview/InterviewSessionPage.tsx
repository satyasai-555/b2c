import {useCallback, useEffect, useRef, useState} from "react";
import {Link, useLocation, useNavigate} from "react-router";
import {LogOut} from "lucide-react";
import InterviewHeader from "../../components/layout/InterviewHeader";
import {useKeycloak} from "../../components/auth/KeycloakProvider";
import InterviewNavigationGuard from "./safety/InterviewNavigationGuard";
import {executionNavigationRisk} from "./safety/interviewSafety";
import {interviewApiClient} from "../../services/interviewApiClient";
import {captureSettled, completeInterview, completionReady, evaluationUrl} from "./interviewCompletion";
import {readSessionId} from "./readySession";
import {safeInterviewError} from "./useReadySession";
import {clearExecutionHandoff, readExecutionHandoff} from "./executionHandoff";
import {
    buildAnswer,
    canTerminate,
    elapsedLabel,
    endExecution,
    isActive,
    loadExecution,
    sameQuestion,
    sendAnswer,
    submissionResolved
} from "./interviewExecution";
import RecordingPanel from "./recording/RecordingPanel";
import RecordingUploadPanel from "./recording/RecordingUploadPanel";
import {RecordingUpload, initialUpload, uploadsVerified} from "./recording/recordingUpload";
import {useInterviewCapture} from "./recording/useInterviewCapture";
import LiveTranscript from "./speech/LiveTranscript";
import type {ExecutionSnapshot} from "./interviewExecution";
import type {InterviewAnswerRequest, InterviewProgressResponse} from "./types/interviewSession";

const panel = "rounded-2xl border border-indigo-100 bg-white p-6 shadow-sm";
const button = "rounded-xl bg-[#534db6] px-5 py-3 font-semibold text-white disabled:cursor-not-allowed disabled:opacity-40";
const secondary = "rounded-xl border border-indigo-200 px-5 py-3 font-semibold text-[#262665] disabled:opacity-40";

export default function InterviewSessionPage() {
    const location = useLocation();
    const auth = useKeycloak();
    const navigate = useNavigate();
    const [recovery, setRecovery] = useState<"checking" | "prompt" | "continue">("checking");
    const [loginError, setLoginError] = useState("");
    useEffect(() => {
        const navigation = performance.getEntriesByType("navigation")[0] as PerformanceNavigationTiming | undefined;
        setRecovery(navigation?.type === "reload" && new URL(navigation.name).pathname === "/interview/session" ? "prompt" : "continue");
    }, []);
    const id = readSessionId(location.search);
    const subject = auth.authenticated ? auth.subject : undefined;
    if (!auth.ready || recovery === "checking") return <main className="grid min-h-screen place-items-center bg-[#f8faff]"><p role="status">Restoring your interview…</p></main>;
    if (!id || !subject || recovery === "prompt") return <main className="grid min-h-screen place-items-center bg-[#f8faff] p-6">
        <section role="alertdialog" aria-modal="true" aria-labelledby="interrupted-title" className="w-full max-w-md rounded-2xl border border-indigo-100 bg-white p-7 text-[#202052] shadow-xl">
            <h1 id="interrupted-title" className="text-xl font-bold">Interview interrupted</h1>
            <p className="my-4 text-sm leading-6">{!id ? "This interview link is invalid. Return home to set up an interview." : !subject ? "Your sign-in session has ended. Sign in again to continue your saved interview, or return to the landing page." : "The page was refreshed. Continue from your saved question or return to the landing page. Recordings from before the refresh cannot be restored; continuing starts a new recording."}</p>
            {loginError && <p role="alert" className="mb-4 text-sm text-red-700">{loginError}</p>}
            <div className="flex flex-wrap gap-3"><button className="rounded-xl border border-indigo-200 px-4 py-3 font-semibold" onClick={() => navigate("/", {replace: true})}>Return to landing page</button>{id && <button autoFocus className="rounded-xl bg-[#534db6] px-4 py-3 font-semibold text-white" onClick={() => {
                if (subject) setRecovery("continue");
                else void auth.login().catch(() => setLoginError("Unable to sign in. Please try again."));
            }}>{subject ? "Continue interview" : "Sign in to continue"}</button>}</div>
        </section>
    </main>;
    return <Execution key={`${subject}:${id}`} id={id} subject={subject}/>;
}

function Execution({id, subject}: { id: string; subject: string }) {
    const navigate = useNavigate();
    const allowedNavigation = useRef<string | null>(null);
    const automaticCompletion = useRef(false);
    const automaticUpload = useRef(false);
    const [endedDismissed, setEndedDismissed] = useState(false);
    const ownsSession = true;
    const [handoff] = useState(() => readExecutionHandoff(subject, id));
    const {capture, state: recording} = useInterviewCapture();
    const [uploadState, setUploadState] = useState(initialUpload);
    const [upload] = useState(() => new RecordingUpload(setUploadState));
    useEffect(() => {
        upload.activate();
        return () => upload.dispose();
    }, [upload]);
    const [snapshot, setSnapshot] = useState<ExecutionSnapshot | null>(null);
    const [busy, setBusy] = useState<"check" | "answer" | "terminate" | "complete" | null>("check");
    const [checked, setChecked] = useState(false);
    const [allowed, setAllowed] = useState(false);
    const [unresolved, setUnresolved] = useState(false);
    const [text, setText] = useState("");
    const speechBusy = false;
    const speechLock = useRef(false);
    const prepareTranscript = useRef<(() => Promise<string>) | null>(null);
    const [error, setError] = useState("");
    const [confirmEnd, setConfirmEnd] = useState(false);
    const [now, setNow] = useState(() => Date.now());
    const request = useRef<AbortController | null>(null);
    const baseline = useRef<InterviewProgressResponse | null>(null);
    const initialChecked = useRef(false);
    const sent = useRef<InterviewAnswerRequest | null>(null);
    const dialog = useRef<HTMLDialogElement>(null);

    const check = useCallback(async () => {
        if (request.current || speechLock.current || upload.state.busy) return;
        const controller = new AbortController();
        request.current = controller;
        setBusy("check");
        setChecked(false);
        setError("");
        setConfirmEnd(false);
        try {
            const result = await loadExecution(interviewApiClient, id, controller.signal);
            if (controller.signal.aborted) return;
            const progress = result.progress;
            if (progress && baseline.current && (progress.answeredQuestions < baseline.current.answeredQuestions
                || (baseline.current.status === "IN_PROGRESS" && progress.status === "STARTED")
                || (baseline.current.allQuestionsAnswered && !progress.allQuestionsAnswered))) {
                throw new Error("Interview progress moved backwards.");
            }
            if (!initialChecked.current) {
                initialChecked.current = true;
                setAllowed(!!progress && isActive(progress.status) && !progress.nextQuestionDecisionPending
                    && !progress.allQuestionsAnswered
                    && (!handoff || sameQuestion(handoff.start.firstQuestion, progress.currentQuestion)));
            } else if (progress && baseline.current && !sent.current
                && !progress.allQuestionsAnswered && (progress.nextQuestionDecisionPending
                    || !sameQuestion(baseline.current.currentQuestion, progress.currentQuestion))) {
                // A different tab or interrupted run changed progress. Do not adopt it silently.
                setAllowed(false);
                setText("");
            }
            if (sent.current && progress && submissionResolved(progress, sent.current)) {
                sent.current = null;
                setUnresolved(false);
                setText("");
            }
            if (!progress) {
                sent.current = null;
                setUnresolved(false);
                setText("");
                setAllowed(false);
            }
            baseline.current = progress;
            setSnapshot(result);
            setChecked(true);
        } catch (cause) {
            if (!controller.signal.aborted) {
                setSnapshot(null);
                setError(safeInterviewError(cause));
            }
        } finally {
            if (request.current === controller) {
                request.current = null;
                setBusy(null);
            }
        }
    }, [id, handoff, upload]);

    useEffect(() => {
        clearExecutionHandoff(handoff);
        void check();
        return () => {
            const current = request.current;
            request.current = null;
            current?.abort();
        };
    }, [check, handoff]);

    const progress = snapshot?.progress ?? null;
    const status = progress?.status ?? snapshot?.session.status;
    const active = status !== undefined && isActive(status);
    const terminal = checked && (status === "COMPLETED" || status === "TERMINATED");

    // The Ready screen already verified microphone/camera permissions. Start the
    // actual interview capture as soon as the fresh handoff and backend session
    // are both ready; there is no second consent step in the interview screen.
    useEffect(() => {
        if (!checked || !allowed || !active || busy || unresolved
            || progress?.allQuestionsAnswered || progress?.nextQuestionDecisionPending
            || capture.state.phase !== "idle") return;
        void capture.start(handoff?.microphoneDeviceId ?? null, handoff?.cameraDeviceId ?? null);
    }, [handoff, checked, allowed, active, busy, unresolved,
        progress?.allQuestionsAnswered, progress?.nextQuestionDecisionPending,
        capture, capture.state.phase]);

    async function uploadRecordings() {
        const result = capture.completed;
        if (!terminal || !result || request.current || upload.state.busy) return;
        await upload.run(interviewApiClient, id, result);
        if (uploadsVerified(upload.state)) capture.releaseUploaded();
    }

    const completable = ownsSession && checked && completionReady(snapshot) && !busy && !speechBusy && !unresolved && captureSettled(recording.phase) && !uploadState.busy;
    const answer = buildAnswer(progress, text);
    const canSubmit = ownsSession && checked && allowed && !unresolved && !busy && !speechBusy && recording.phase === "recording" && answer !== null;
    const terminable = ownsSession && checked && status !== undefined && canTerminate(status) && !busy && !speechBusy && recording.phase !== "acquiring" && recording.phase !== "stopping";
    useEffect(() => {
        if (!checked) return;
        if (status === "TERMINATED") capture.stop("terminated");
        else if (progress?.allQuestionsAnswered) capture.stop("answered");
        else if (!active || !allowed) capture.interrupt();
    }, [checked, active, allowed, status, progress?.allQuestionsAnswered, capture]);
    useEffect(() => {
        if (!active) return;
        const timer = window.setInterval(() => setNow(Date.now()), 1000);
        return () => window.clearInterval(timer);
    }, [active]);
    useEffect(() => {
        if (confirmEnd) dialog.current?.showModal(); else dialog.current?.close();
    }, [confirmEnd]);

    async function submit() {
        if (!snapshot || !answer || !canSubmit || request.current || sent.current || speechLock.current || capture.state.phase !== "recording") return;
        const controller = new AbortController();
        request.current = controller;
        sent.current = answer;
        setBusy("answer");
        setError("");
        try {
            const transcript = prepareTranscript.current ? await prepareTranscript.current() : text;
            sent.current = buildAnswer(progress, transcript);
            setUnresolved(true);
            const next = await sendAnswer(interviewApiClient, snapshot, transcript, controller.signal);
            if (controller.signal.aborted) return;
            baseline.current = next;
            setSnapshot({session: snapshot.session, progress: next});
            setChecked(true);
            if (submissionResolved(next, answer)) {
                sent.current = null;
                setUnresolved(false);
                setText("");
            }
        } catch (cause) {
            if (!controller.signal.aborted) {
                setError(safeInterviewError(cause));
                // Same token after a failed AI request does not prove AI did not process it.
                // Never automatically or blindly resend; only a verified advance unlocks input.
                setChecked(true);
                setUnresolved(true);
            }
        } finally {
            if (request.current === controller) {
                request.current = null;
                setBusy(null);
            }
        }
    }

    async function complete() {
        if (!snapshot || !completable || request.current || speechLock.current || upload.state.busy || !captureSettled(capture.state.phase)) return;
        if (!capture.completed && capture.state.phase !== "uploaded" && !window.confirm("Recordings are unavailable. Complete your answered interview without verified recordings?")) return;
        const controller = new AbortController();
        request.current = controller;
        setBusy("complete");
        setChecked(false);
        setError("");
        setAllowed(false);
        try {
            const result = await completeInterview(interviewApiClient, snapshot, controller.signal);
            if (controller.signal.aborted) return;
            baseline.current = null;
            sent.current = null;
            setSnapshot(result);
            setUnresolved(false);
            setText("");
            setChecked(true);
        } catch (cause) {
            if (!controller.signal.aborted) {
                setSnapshot(null);
                setError(safeInterviewError(cause));
            }
        } finally {
            if (request.current === controller) {
                request.current = null;
                setBusy(null);
            }
        }
    }

    useEffect(() => {
        if (!unresolved || busy || !sent.current) return;
        const controller = new AbortController();
        let timer: ReturnType<typeof setTimeout>;
        let attempts = 0;
        const refresh = async () => {
            try {
                const result = await loadExecution(interviewApiClient, id, controller.signal);
                if (controller.signal.aborted) return;
                if (result.progress && sent.current && submissionResolved(result.progress, sent.current)) {
                    baseline.current = result.progress;
                    sent.current = null;
                    setSnapshot(result);
                    setText("");
                    setUnresolved(false);
                    setError("");
                    return;
                }
            } catch { if (controller.signal.aborted) return; }
            if (++attempts < 30) timer = setTimeout(() => void refresh(), 2000);
            else setError("The answer outcome is still pending. Your recording continues; do not submit the same answer again.");
        };
        timer = setTimeout(() => void refresh(), 1000);
        return () => { controller.abort(); clearTimeout(timer); };
    }, [unresolved, busy, id]);

    async function terminate() {
        if (!snapshot || !terminable || !confirmEnd || request.current || speechLock.current) return;
        const controller = new AbortController();
        request.current = controller;
        setBusy("terminate");
        setChecked(false);
        setError("");
        setConfirmEnd(false);
        setAllowed(false);
        try {
            const result = await endExecution(interviewApiClient, snapshot, controller.signal);
            if (controller.signal.aborted) return;
            sent.current = null;
            baseline.current = null;
            setSnapshot(result);
            setText("");
            setUnresolved(false);
            setAllowed(false);
            setChecked(true);
        } catch (cause) {
            if (!controller.signal.aborted) {
                setSnapshot(null);
                setError(safeInterviewError(cause));
            }
        } finally {
            if (request.current === controller) {
                request.current = null;
                setBusy(null);
            }
        }
    }

    useEffect(() => {
        if (completable && !automaticCompletion.current) {
            automaticCompletion.current = true;
            void complete();
        }
    }, [completable]);
    useEffect(() => {
        if (terminal && recording.phase === "ready" && !automaticUpload.current && !busy) {
            automaticUpload.current = true;
            void uploadRecordings();
        }
    }, [terminal, recording.phase, uploadState, busy, id, navigate]);

    // Keep the question and speech component mounted while Java determines the
    // next turn. Media capture belongs to the session, not a render/loading state.
    const q = allowed ? progress?.currentQuestion : null;
    const navigationRisk = executionNavigationRisk({
        active: ownsSession && (active || (allowed && !terminal)),
        requestPending: busy !== null,
        unresolved,
        speechBusy,
        uploadBusy: uploadState.busy,
        phase: recording.phase
    });
    return <div className="min-h-screen bg-[#f8faff] text-[#202052]">
        <InterviewNavigationGuard active={navigationRisk} allow={allowedNavigation}/>
        <InterviewHeader guardLogout={active} onBack={terminable ? () => setConfirmEnd(true) : undefined}/>
        <main className="mx-auto max-w-[1120px] px-4 py-5 sm:px-6">
            <div className="grid items-stretch gap-4 xl:grid-cols-[220px_minmax(0,1fr)_220px]">
                <aside className={panel}>
                    <h2 className="text-xl font-bold">Your interview</h2>
                    <p className="mt-4 text-lg font-semibold">{snapshot?.session.targetRole || (snapshot?.session.interviewType === "JD_BASED" ? "Job description interview" : "Interview")}</p>
                    <p className="mt-2 text-sm">{snapshot?.session.totalQuestions ?? "—"} practice questions</p>
                    <p className="mt-1 text-sm text-slate-500">English voice transcription</p>
                    <div className="mt-4 flex flex-wrap gap-2">{snapshot?.session.selectedSkills.map(skill => <span
                        className="rounded-full bg-violet-50 px-3 py-1 text-xs" key={skill}>{skill}</span>)}</div>
                    <p className="mt-6 text-sm leading-7 text-slate-600">Use real examples. Explain your contribution,
                        reasoning and result.</p>
                </aside>
                <section className={`${panel} min-w-0`} aria-busy={busy !== null}>
                    <div className="mb-3 flex items-center justify-between px-1 text-sm">
                        <span className="inline-flex items-center gap-2 font-semibold text-emerald-600"><span className="h-2 w-2 rounded-full bg-emerald-500"/>Live</span>
                        <span className="text-sm font-semibold text-[#202052]">{recording.phase === "paused" ? "Paused" : elapsedLabel(snapshot?.session.startedAt ?? null, now)}</span>
                        {(recording.phase === "recording" || recording.phase === "paused") &&
                            <button type="button" className="rounded-full bg-indigo-100 px-4 py-2 font-semibold text-brand"
                                    onClick={() => recording.phase === "recording" ? capture.pause() : capture.resume()}>
                                {recording.phase === "recording" ? "Ⅱ Pause" : "▶ Resume"}
                            </button>}
                    </div>
                    <div className="relative mb-6 min-h-72 rounded-xl bg-linear-to-br from-sky-100 to-indigo-100 px-6 py-8 text-center">
                        <div aria-hidden="true"
                             className="mx-auto mb-4 grid h-20 w-20 place-items-center rounded-full border-4 border-white bg-[#242567] text-3xl text-sky-300">✦
                        </div>
                        <h2 className="text-xl font-bold">Take your time. Tell your story.</h2>
                        <p className="mt-2 text-sm">
                        Speak your answer clearly into the microphone
                        while interview recording is active.
                      </p>
                        <RecordingPanel state={recording} canStop={true} compact
                                        onStop={() => capture.interrupt()} onCancel={() => capture.cancelAcquisition()}
                                        onPause={() => capture.pause()} onResume={() => capture.resume()}/>
                    </div>
                    {(recording.phase === "ready" || recording.phase === "uploaded") &&
                        <RecordingUploadPanel state={uploadState} terminal={terminal} enabled={ownsSession && !busy}
                                              onUpload={() => void uploadRecordings()}
                                              onCancel={() => upload.cancel()}/>}
                    {error &&
                        <p role="alert" className="my-4 rounded-xl bg-red-50 p-4 text-sm text-red-800">{error}</p>}
                    {busy && <p role="status"
                                className="my-4 text-sm">{busy === "check" ? "Checking interview status…" : busy === "answer" ? "Submitting your answer and determining the next question…" : busy === "complete" ? "Completing your interview…" : "Terminating interview…"}</p>}
                    {checked && status === "TERMINATED" &&
                        <p role="status">This interview has been terminated. No evaluation is generated.</p>}
                    {checked && status === "COMPLETED" && <div className="rounded-xl bg-emerald-50 p-5 space-y-3"><h3
                        className="text-lg font-bold">Interview completed</h3><p
                        className="text-sm">{uploadsVerified(uploadState) ? "Your recordings have been verified." : recording.phase === "ready" ? "Upload and verify your recordings before continuing to evaluation." : "Recording verification is not confirmed on this page."}</p>
                        {captureSettled(recording.phase) && !uploadState.busy && !busy &&
                            <Link className="inline-block rounded-xl bg-[#534db6] px-5 py-3 font-semibold text-white"
                                  to={evaluationUrl(id)} onClick={event => {
                                if (request.current || upload.state.busy || (!uploadsVerified(upload.state) && recording.phase !== "ready" && !window.confirm("Recording verification is not confirmed. Continue to evaluation? Any recordings still in this browser will be lost."))) event.preventDefault();
                            }}>Continue to evaluation</Link>}</div>}
                    {checked && progress?.allQuestionsAnswered &&
                        <div className="rounded-xl bg-emerald-50 p-5"><h3 className="text-lg font-bold">All interview
                            questions completed</h3><p className="mt-2 text-sm">The backend has confirmed the end of
                            questions. Complete your interview after recording finalization.</p>
                            <button type="button" className={`${button} mt-4`} disabled={!completable}
                                    onClick={() => void complete()}>Complete interview
                            </button>
                        </div>}
                    {checked && active && !allowed && !progress?.allQuestionsAnswered &&
                        <p role="status" className="my-4 text-sm">This interview was not opened through a fresh
                            Ready-screen handoff, or its state has changed. Automatic resumption is disabled. You may
                            check its status or terminate it explicitly.</p>}
                    {checked && active && progress?.nextQuestionDecisionPending &&
                        <p role="status" className="my-4 text-sm">The next question is being determined. Check status
                            manually; do not submit again.</p>}
                    {unresolved && !busy && !progress?.allQuestionsAnswered &&
                        <p role="alert" className="my-4 text-sm">The previous submission is not confirmed. Check status
                            to see whether the backend advanced. If it remains unchanged, do not resend; contact support
                            or explicitly terminate the interview.</p>}
                    {q && <form className="rounded-xl border border-indigo-100 bg-white p-5" onSubmit={event => {
                        event.preventDefault();
                        void submit();
                    }}>
                        <span
                            className="rounded-full bg-indigo-50 px-3 py-1 text-xs">Main question {q.sequenceNumber} of {progress?.totalQuestions}{q.followUp ? " · Follow-up" : ""}</span>
                        <h2 className="my-5 whitespace-pre-wrap break-words text-lg font-bold leading-8">{q.question}</h2>
                        {recording.phase === "recording" && <LiveTranscript key={q.answerToken} sessionId={id}
                            acquire={() => capture.cloneMicrophone()} answer={text} onAnswer={setText}
                            prepare={prepareTranscript} />}
                        <div className="mt-5 flex items-center justify-between gap-3"><button type="button" className={secondary} disabled={!terminable} onClick={() => setConfirmEnd(true)}><LogOut size={16} className="mr-2 inline"/>End interview</button><button type="submit" className={`${button}`} disabled={!canSubmit}>{q.sequenceNumber === progress?.totalQuestions ? "Finish interview" : "Next question"} <span aria-hidden="true">→</span></button></div>
                    </form>}
                    <div className="mt-6 flex flex-wrap items-center gap-3">
                        {status && ["COMPLETED", "TERMINATED"].includes(status) && checked && recording.phase !== "stopping" && recording.phase !== "recording" && !uploadState.busy &&
                            <Link to="/" className="font-semibold text-brand underline">Return home</Link>}
                    </div>
                </section>
                <aside className={panel}>
                    <h2 className="text-lg font-bold">Question progress <span className="float-right">{progress?.answeredQuestions ?? 0} / {progress?.totalQuestions ?? snapshot?.session.totalQuestions ?? 0}</span></h2>
                    <div className="mt-4 flex gap-1">{Array.from({length: progress?.totalQuestions ?? snapshot?.session.totalQuestions ?? 0}, (_, i) => <span key={i} className={`h-1.5 flex-1 rounded-full ${i < (progress?.answeredQuestions ?? 0) ? "bg-indigo-500" : "bg-slate-200"}`}/>)}</div>
                    <section className="mt-5 rounded-xl border border-indigo-100 p-4"><h3 className="font-bold">Your performance (so far)</h3>{["Communication", "Problem solving", "Technical knowledge", "Overall impression"].map(label => <div key={label} className="mt-4"><div className="flex justify-between text-xs"><span>{label}</span><span>—</span></div><div className="mt-2 h-1.5 rounded-full bg-slate-200"/></div>)}</section>
                    <section className="mt-4 rounded-xl bg-sky-50 p-4 text-xs leading-5"><h3 className="font-bold text-amber-500">★ &nbsp;Keep in mind</h3><p className="mt-2">There is no right or wrong answer. We’re looking for your thought process, problem solving approach and how you communicate your ideas.</p></section>
                    <section className="mt-4 rounded-xl border border-indigo-100 p-4 text-xs"><h3 className="font-bold">Need help?</h3><p className="mt-2">If you face any issues, contact our support team.</p><button type="button" className="mt-3 rounded-lg border border-indigo-300 px-3 py-2 font-semibold">Contact support</button></section>
                </aside>
            </div>
        </main>
        {terminal && !endedDismissed && <div role="dialog" aria-modal="true" aria-labelledby="interview-ended-title" className="fixed inset-0 z-[100] grid place-items-center bg-slate-950/35 p-4">
            <section className="w-full max-w-[420px] rounded-2xl border border-indigo-100 bg-white p-7 text-[#202052] shadow-xl">
                <button type="button" aria-label="Close interview ended dialog" className="float-right text-indigo-500" onClick={() => setEndedDismissed(true)}>×</button>
                <span className="mb-5 grid h-11 w-11 place-items-center rounded-xl bg-sky-50 text-blue-500"><LogOut size={22}/></span>
                <h2 id="interview-ended-title" className="text-2xl font-bold">Interview ended</h2>
                <p role="status" className="mb-5 mt-2 text-sm text-slate-500">{uploadsVerified(uploadState) ? "Your recorded answers are ready for review." : "Saving your interview recordings…"}</p>
                <div className="mb-5 rounded-lg border border-blue-100 bg-sky-50/60 p-4 text-xs leading-6">
                    <p className="font-bold">{snapshot?.session.targetRole || "Job description interview"}<span className="float-right">{elapsedLabel(snapshot?.session.startedAt ?? null, now)}</span></p>
                    <p>Session ended</p>
                    <p className="mt-3 border-t border-blue-100 pt-3">{status === "COMPLETED" ? "Your recorded answers are ready for review in the interview report." : "Your interview ended early. View the analysis page for this session’s status."}</p>
                </div>
                {!captureSettled(recording.phase) || uploadState.busy ? <p role="status" className="mb-4 text-sm">Finalizing and verifying audio and video…</p> : null}
                {uploadState.error && <p role="alert" className="mb-4 text-sm text-red-700">{uploadState.error}</p>}
                {!uploadsVerified(uploadState) && recording.phase === "ready" && !uploadState.busy && <button className={`${secondary} mb-3 w-full`} onClick={() => void uploadRecordings()}>Retry saving recordings</button>}
                <button type="button" className={`${button} w-full`} disabled={!captureSettled(recording.phase) || uploadState.busy || busy !== null || (recording.phase === "ready" && !uploadsVerified(uploadState))} onClick={() => {
                    const destination = evaluationUrl(id);
                    allowedNavigation.current = destination;
                    navigate(destination, {replace: true});
                }}>View interview report →</button>
            </section>
        </div>}
        <dialog ref={dialog} onCancel={event => {
            event.preventDefault();
            setConfirmEnd(false);
        }} className="m-auto max-w-md rounded-2xl bg-white p-6 text-[#202052] shadow-xl backdrop:bg-black/40">
            <button type="button" aria-label="Close end interview dialog" className="float-right text-indigo-500" onClick={() => setConfirmEnd(false)}>×</button>
            <span className="mb-5 grid h-12 w-12 place-items-center rounded-xl bg-sky-50 text-blue-500"><LogOut size={22}/></span>
            <h2 className="text-xl font-bold">End interview?</h2>
            <p className="mb-5 mt-2 text-sm text-slate-500">Ending now will stop this interview session.</p>
            <div className="mb-5 rounded-lg border border-blue-100 bg-sky-50/60 p-4 text-xs">
                <p className="font-bold">{snapshot?.session.targetRole || "Job description interview"}<span className="float-right">{elapsedLabel(snapshot?.session.startedAt ?? null, now)}</span></p>
                <p className="mt-2">Question {progress?.currentQuestion?.sequenceNumber ?? progress?.answeredQuestions ?? 0} of {snapshot?.session.totalQuestions ?? 0}</p>
                <p className="mt-4 border-t border-blue-100 pt-3 leading-5">Only recorded responses can be assessed. Unanswered questions may limit your feedback. Ending early saves recordings but does not generate an evaluation.</p>
            </div>
            <div className="grid grid-cols-[1.3fr_1fr] gap-3">
                <button type="button" className={button} onClick={() => setConfirmEnd(false)}>Continue interview</button>
                <button type="button"
                        className={secondary}
                        disabled={!terminable} onClick={() => void terminate()}>End interview
                </button>
            </div>
        </dialog>
    </div>;
}
