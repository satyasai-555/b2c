import {useCallback, useEffect, useRef, useState} from "react";
import {Link, useLocation} from "react-router";
import {Clock3, LogOut} from "lucide-react";
import InterviewHeader from "../../components/layout/InterviewHeader";
import {useKeycloak} from "../../components/auth/KeycloakProvider";
import InterviewNavigationGuard from "./safety/InterviewNavigationGuard";
import SessionLeaseNotice from "./safety/SessionLeaseNotice";
import {useSessionLease} from "./safety/useSessionLease";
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
import SpeechControls from "./speech/SpeechControls";
import RecordingPanel from "./recording/RecordingPanel";
import RecordingUploadPanel from "./recording/RecordingUploadPanel";
import {RecordingUpload, initialUpload, uploadsVerified} from "./recording/recordingUpload";
import {useInterviewCapture} from "./recording/useInterviewCapture";
import type {ExecutionSnapshot} from "./interviewExecution";
import type {InterviewAnswerRequest, InterviewProgressResponse} from "./types/interviewSession";

const panel = "rounded-2xl border border-indigo-100 bg-white p-6 shadow-sm";
const button = "rounded-xl bg-[#534db6] px-5 py-3 font-semibold text-white disabled:cursor-not-allowed disabled:opacity-40";
const secondary = "rounded-xl border border-indigo-200 px-5 py-3 font-semibold text-[#262665] disabled:opacity-40";

export default function InterviewSessionPage() {
    const location = useLocation();
    const auth = useKeycloak();
    const id = readSessionId(location.search);
    const subject = auth.authenticated ? auth.subject : undefined;
    if (!id || !auth.ready || !subject) return <main className="wrap py-16">
        <h1 className="heading">Interview session</h1>
        <p role="status">{!id ? "A valid interview session ID is required." : !auth.ready ? "Checking authentication…" : "Sign in with your candidate account to continue."}</p>
        <Link className="primary mt-6" to="/">Return home</Link>
    </main>;
    return <Execution key={`${subject}:${id}:${location.key}`} id={id} subject={subject}/>;
}

function Execution({id, subject}: { id: string; subject: string }) {
    const lease = useSessionLease(id);
    const ownsSession = lease.status === "held";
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
    const [speechBusy, setSpeechBusy] = useState(false);
    const speechLock = useRef(false);
    const updateSpeechBusy = useCallback((value: boolean) => {
        speechLock.current = value;
        setSpeechBusy(value);
    }, []);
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
                setAllowed(!!handoff && progress?.status === "STARTED" && !progress.nextQuestionDecisionPending
                    && !progress.allQuestionsAnswered && sameQuestion(handoff.start.firstQuestion, progress.currentQuestion));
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

    async function uploadRecordings() {
        const result = capture.completed;
        if (!lease.held() || !terminal || !result || request.current || upload.state.busy) return;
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
        if (!lease.held() || !snapshot || !answer || !canSubmit || request.current || sent.current || speechLock.current || capture.state.phase !== "recording") return;
        const controller = new AbortController();
        request.current = controller;
        sent.current = answer;
        setUnresolved(true);
        setBusy("answer");
        setError("");
        setChecked(false);
        try {
            const next = await sendAnswer(interviewApiClient, snapshot, text, controller.signal);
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
                setSnapshot(null);
            }
        } finally {
            if (request.current === controller) {
                request.current = null;
                setBusy(null);
            }
        }
    }

    async function complete() {
        if (!lease.held() || !snapshot || !completable || request.current || speechLock.current || upload.state.busy || !captureSettled(capture.state.phase)) return;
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

    async function terminate() {
        if (!lease.held() || !snapshot || !terminable || !confirmEnd || request.current || speechLock.current) return;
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

    const q = ownsSession && checked && allowed && !progress?.nextQuestionDecisionPending && !unresolved ? progress?.currentQuestion : null;
    const time = elapsedLabel(snapshot?.session.startedAt ?? null, now);
    const title = snapshot?.session.targetRole || (snapshot?.session.interviewType === "JD_BASED" ? "JD Based interview" : "Your interview");
    const navigationRisk = executionNavigationRisk({
        active: ownsSession && (active || (allowed && !terminal)),
        requestPending: busy !== null,
        unresolved,
        speechBusy,
        uploadBusy: uploadState.busy,
        phase: recording.phase
    });
    return <div className="min-h-screen bg-[#f8faff] text-[#202052]">
        <InterviewNavigationGuard active={navigationRisk}/>
        <InterviewHeader onBack={terminable ? () => setConfirmEnd(true) : undefined}/>
        <main className="wrap py-8">
            <SessionLeaseNotice status={lease.status} retry={() => {
                setChecked(false);
                lease.retry();
            }}/>
            <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
                <div><p className="text-xs font-bold uppercase tracking-widest text-brand">Interview practice</p><h1
                    className="mt-2 text-3xl font-bold">{title}</h1></div>
                {active && <span
                    className="inline-flex items-center gap-2 rounded-full border border-indigo-100 bg-white px-4 py-2 text-sm"><Clock3
                    size={16} aria-hidden="true"/> Session time {time}</span>}
            </div>
            <div className="grid items-start gap-6 xl:grid-cols-[240px_minmax(0,1fr)_260px]">
                <aside className={panel}>
                    <h2 className="text-xl font-bold">Your interview</h2>
                    <p className="mt-4 text-sm">{snapshot?.session.totalQuestions ?? "—"} main questions</p>
                    <div className="mt-4 flex flex-wrap gap-2">{snapshot?.session.selectedSkills.map(skill => <span
                        className="rounded-full bg-violet-50 px-3 py-1 text-xs" key={skill}>{skill}</span>)}</div>
                    <p className="mt-6 text-sm leading-7 text-slate-600">Use real examples. Explain your contribution,
                        reasoning and result.</p>
                    <RecordingPanel state={recording}
                                    canStart={ownsSession && !!handoff && checked && allowed && active && !busy && !unresolved && !progress?.allQuestionsAnswered && !progress?.nextQuestionDecisionPending}
                                    canStop={true} onStart={() => {
                        if (lease.held() && !request.current && !speechLock.current && checked && allowed && active && !unresolved && !progress?.allQuestionsAnswered && !progress?.nextQuestionDecisionPending) void capture.start(handoff?.microphoneDeviceId ?? null, handoff?.cameraDeviceId ?? null);
                    }}
                                    onStop={() => capture.interrupt()} onCancel={() => capture.cancelAcquisition()}/>
                    {(recording.phase === "ready" || recording.phase === "uploaded") &&
                        <RecordingUploadPanel state={uploadState} terminal={terminal} enabled={ownsSession && !busy}
                                              onUpload={() => void uploadRecordings()}
                                              onCancel={() => upload.cancel()}/>}
                </aside>
                <section className={`${panel} min-w-0`} aria-busy={busy !== null}>
                    <div className="mb-6 rounded-xl bg-linear-to-br from-sky-100 to-indigo-100 px-6 py-8 text-center">
                        <div aria-hidden="true"
                             className="mx-auto mb-4 grid h-20 w-20 place-items-center rounded-full border-4 border-white bg-[#242567] text-3xl text-sky-300">✦
                        </div>
                        <h2 className="text-xl font-bold">Take your time. Tell your story.</h2>
                      <p className="mt-2 text-sm">
                        Speak your answer clearly into the microphone
                        while interview recording is active.
                      </p>
                    </div>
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
                    {q && <form onSubmit={event => {
                        event.preventDefault();
                        void submit();
                    }}>
                        <span
                            className="rounded-full bg-indigo-50 px-3 py-1 text-xs">Main question {q.sequenceNumber} of {progress?.totalQuestions}{q.followUp ? " · Follow-up" : ""}</span>
                        <h2 className="my-5 whitespace-pre-wrap break-words text-xl font-bold leading-8">{q.question}</h2>
                        {recording.phase === "recording" &&
                            <SpeechControls key={q.answerToken} sessionId={id} question={q.question}
                                            acquireMicrophone={() => capture.cloneMicrophone()} answer={text}
                                            onAnswer={setText} onBusy={updateSpeechBusy}/>}
                        <button type="submit" className={`${button} mt-4`} disabled={!canSubmit}>Submit answer</button>
                    </form>}
                    <div className="mt-6 flex flex-wrap items-center gap-3">
                        <button type="button" className={secondary}
                                disabled={busy !== null || uploadState.busy || speechBusy || recording.phase === "acquiring" || recording.phase === "stopping"}
                                onClick={() => void check()}>Check interview status
                        </button>
                        {status && ["COMPLETED", "TERMINATED"].includes(status) && checked && recording.phase !== "stopping" && recording.phase !== "recording" && !uploadState.busy &&
                            <Link to="/" className="font-semibold text-brand underline">Return home</Link>}
                    </div>
                </section>
                <aside className={panel}>
                    <h2 className="text-xl font-bold">Progress</h2>
                    <p className="mt-4 text-sm">{checked ? status ?? "Unavailable" : "Checking required"}</p>
                    {checked && progress && <><p
                        className="mt-3 text-sm">{progress.answeredQuestions} of {progress.totalQuestions} main
                        questions completed</p>
                        <progress aria-label="Main questions answered" className="mt-2 w-full"
                                  value={progress.answeredQuestions} max={progress.totalQuestions}/>
                    </>}
                    <button type="button" className={`${secondary} mt-6 inline-flex items-center gap-2`}
                            disabled={!terminable} onClick={() => setConfirmEnd(true)}><LogOut size={18}
                                                                                               aria-hidden="true"/> End
                        interview
                    </button>
                </aside>
            </div>
        </main>
        <dialog ref={dialog} onCancel={event => {
            event.preventDefault();
            setConfirmEnd(false);
        }} className="m-auto max-w-md rounded-2xl bg-white p-6 text-[#202052] shadow-xl backdrop:bg-black/40">
            <h2 className="text-xl font-bold">Terminate this interview?</h2>
            <p className="my-4 text-sm">This ends the interview permanently. It is not the same as successful
                completion, and no evaluation will be generated.</p>
            <div className="flex flex-wrap justify-end gap-3">
                <button type="button" className={secondary} onClick={() => setConfirmEnd(false)}>Keep interview</button>
                <button type="button"
                        className="rounded-xl bg-red-700 px-5 py-3 font-semibold text-white disabled:opacity-40"
                        disabled={!terminable} onClick={() => void terminate()}>Terminate interview
                </button>
            </div>
        </dialog>
    </div>;
}
