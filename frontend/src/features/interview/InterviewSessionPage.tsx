import {useCallback, useEffect, useRef, useState} from "react";
import {Link, useLocation} from "react-router";
import {ArrowRight, Check, Clock3, Headphones, LogOut, Sparkles} from "lucide-react";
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
import RecordingUploadPanel from "./recording/RecordingUploadPanel";
import {RecordingUpload, initialUpload, uploadsVerified} from "./recording/recordingUpload";
import {useInterviewCapture} from "./recording/useInterviewCapture";
import type {ExecutionSnapshot} from "./interviewExecution";
import type {InterviewAnswerRequest, InterviewProgressResponse} from "./types/interviewSession";

const panel = "rounded-2xl border border-[#e5eaf3] bg-white p-6 shadow-sm";
const button = "rounded-xl bg-[#2767e9] px-5 py-3 font-semibold text-white disabled:cursor-not-allowed disabled:opacity-40";
const secondary = "rounded-xl border border-[#cbdcf7] px-5 py-3 font-semibold text-[#2767e9] disabled:opacity-40";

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
    const recordingStarted = recording.phase === "recording";
    const canStart = ownsSession && !!handoff && checked && allowed && active && !busy && !unresolved && !progress?.allQuestionsAnswered && !progress?.nextQuestionDecisionPending && recording.phase === "idle";
    const startRecording = () => {
        if (canStart && lease.held() && !request.current && !speechLock.current) void capture.start(handoff?.microphoneDeviceId ?? null, handoff?.cameraDeviceId ?? null);
    };
    const total = progress?.totalQuestions ?? snapshot?.session.totalQuestions ?? 5;
    const current = Math.min(total, (progress?.answeredQuestions ?? 0) + (progress?.allQuestionsAnswered ? 0 : 1));
    return <div className="min-h-screen bg-[#f7f9fd] text-[#17234b]">
        <InterviewNavigationGuard active={navigationRisk}/>
        <main className="mx-auto max-w-[1920px] p-4 lg:p-6">
            <SessionLeaseNotice status={lease.status} retry={() => {
                setChecked(false);
                lease.retry();
            }}/>
            <div className="grid items-start gap-5 lg:grid-cols-[minmax(260px,22%)_minmax(0,1fr)_minmax(270px,23%)]">
                <aside className={panel}>
                    <div className="flex items-center gap-3"><span className="grid h-11 w-11 place-items-center rounded-xl bg-[#2767e9] text-white"><Sparkles size={22}/></span><div><h2 className="text-xl font-bold">AI Interview</h2><p className="text-sm text-slate-500">Your personal interview space</p></div></div>
                    <div className="mt-7 border-t border-slate-100 pt-6"><p className="text-xs font-bold uppercase tracking-wide text-slate-400">Job role</p><h3 className="mt-2 text-lg font-semibold">{title}</h3></div>
                    <div className="mt-6 space-y-5 border-t border-slate-100 pt-6 text-sm"><p className="flex items-center gap-3"><Sparkles size={18} className="text-blue-600"/> Interview type <span className="ml-auto text-slate-500">AI powered</span></p><p className="flex items-center gap-3"><Clock3 size={18} className="text-blue-600"/> Duration <span className="ml-auto text-slate-500">10–15 mins</span></p><p className="flex items-center gap-3"><Check size={18} className="text-blue-600"/> Questions <span className="ml-auto text-slate-500">{total} questions</span></p></div>

                    <div className="mt-4 flex flex-wrap gap-2">{snapshot?.session.selectedSkills.map(skill => <span
                        className="rounded-full bg-violet-50 px-3 py-1 text-xs" key={skill}>{skill}</span>)}</div>
                    <div className="mt-7 rounded-xl bg-[#edf5ff] p-5"><h3 className="flex items-center gap-2 font-semibold text-[#1d5bd3]"><Sparkles size={17}/> Quick tips</h3><ul className="mt-3 list-disc space-y-2 pl-5 text-sm leading-6 text-[#4b6b9b]"><li>Find a quiet, well-lit space</li><li>Speak clearly and naturally</li><li>Take your time to think</li><li>Be yourself!</li></ul></div>
                    <p className="mt-7 border-t border-slate-100 pt-5 text-xs leading-5 text-slate-500">Your microphone and camera are recorded throughout the interview for authorized support and development troubleshooting. Recordings are uploaded to private storage after the interview. Leaving before verification may lose them.</p>
                    {(recording.phase === "ready" || recording.phase === "uploaded") &&
                        <RecordingUploadPanel state={uploadState} terminal={terminal} enabled={ownsSession && !busy}
                                              onUpload={() => void uploadRecordings()}
                                              onCancel={() => upload.cancel()}/>}
                </aside>
                <section className={`${panel} min-w-0 overflow-hidden`} aria-busy={busy !== null}>
                    <div className="mb-5 flex items-center justify-between rounded-xl border border-[#e5eaf3] px-4 py-3"><span className="inline-flex items-center gap-2 text-sm font-semibold text-[#16a75c]"><span className="h-2.5 w-2.5 rounded-full bg-current"/> Live</span><span className="inline-flex items-center gap-2 text-sm"><Clock3 size={16}/> {time}</span></div>
                    <div className="relative grid min-h-[250px] place-items-center overflow-hidden rounded-xl bg-linear-to-br from-[#bbd7ff] via-[#e6eeff] to-[#f5e8ff]">
                        <div className="absolute -left-12 -top-16 h-44 w-44 rounded-full bg-white/20"/><div className="absolute -bottom-20 right-5 h-52 w-52 rounded-full bg-blue-400/10"/>
                        <div aria-hidden="true" className="relative grid h-36 w-36 place-items-center rounded-full border-[10px] border-[#79abef] bg-[#26376f] shadow-xl">
                            <div className="absolute -left-4 top-12 h-12 w-5 rounded-xl bg-[#4085df]"/><div className="absolute -right-4 top-12 h-12 w-5 rounded-xl bg-[#4085df]"/>
                            <div className="relative flex h-16 w-24 items-center justify-center gap-7 rounded-[2rem] bg-[#1b295a]"><span className="h-4 w-3 rounded-full bg-[#85c7ff]"/><span className="h-4 w-3 rounded-full bg-[#85c7ff]"/><span className="absolute bottom-2 h-2 w-8 rounded-b-full border-b-[3px] border-[#85c7ff]"/></div>
                        </div>
                        {recording.preview && <CandidatePreview stream={recording.preview}/>}
                    </div>
                    <div className="my-6 text-center"><p className="text-sm font-semibold text-[#3572e7]">AI Interviewer</p><h2 className="mt-2 text-xl font-semibold">{recordingStarted ? "Take your time. Tell your story." : "Hi! I'm your AI interviewer."}</h2><p className="mt-2 text-sm text-slate-500">{recordingStarted ? "Speak your answer clearly into the microphone while interview recording is active." : "I'll ask you a few questions about your experience. Take your time and answer naturally."}</p></div>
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
                    {recording.phase === "idle" && !terminal && <div className="my-6 rounded-xl border border-[#dbe9ff] bg-[#f4f8ff] p-5 text-center"><p className="font-semibold">Ready when you are</p><p className="mt-2 text-sm text-slate-500">Recording will start when you select Start Interview.</p><button type="button" className={button + " mt-5"} disabled={!canStart} onClick={startRecording}>Start Interview</button></div>}
                    {recording.phase === "acquiring" && <p role="status" className="my-4 text-sm">Waiting for camera and microphone permissions… <button type="button" className="font-semibold text-blue-700 underline" onClick={() => capture.cancelAcquisition()}>Cancel</button></p>}
                    {recording.phase === "recording" && <p role="status" className="my-4 inline-flex items-center gap-2 text-sm font-medium text-red-700"><span className="h-2.5 w-2.5 rounded-full bg-current"/> Recording audio and video</p>}
                    {recording.error && <p role="alert" className="my-4 rounded-xl bg-red-50 p-4 text-sm text-red-800">{recording.error}</p>}
                    {q && recordingStarted && <form onSubmit={event => {
                        event.preventDefault();
                        void submit();
                    }}>
                        <span
                            className="rounded-full bg-indigo-50 px-3 py-1 text-xs">Main question {q.sequenceNumber} of {progress?.totalQuestions}{q.followUp ? " · Follow-up" : ""}</span>
                        <h2 className="my-5 whitespace-pre-wrap break-words text-xl font-bold leading-8">{q.question}</h2>
                        {recording.phase === "recording" &&
                            <SpeechControls key={q.answerToken} sessionId={id} question={q.question} autoStart
                                            acquireMicrophone={() => capture.cloneMicrophone()} answer={text}
                                            onAnswer={setText} onBusy={updateSpeechBusy}/>}
                        <div className="mt-4 rounded-xl bg-[#f7f9fc] p-4"><p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Live transcript</p><p className="mt-2 min-h-10 whitespace-pre-wrap text-sm text-slate-700">{text || "Your answer will appear here as you speak."}</p></div>
                        <button type="submit" className={`${button} mt-4 inline-flex items-center gap-2`} disabled={!canSubmit}>Next question <ArrowRight size={16}/></button>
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
                <aside className="space-y-5">
                  <div className={panel}>
                    <h2 className="text-xl font-bold">Question progress <span className="float-right text-sm text-blue-600">{current}/{total}</span></h2>
                    <p className="mt-4 text-sm">{checked ? status ?? "Unavailable" : "Checking required"}</p>
                    {checked && progress && <><p
                        className="mt-3 text-sm">{progress.answeredQuestions} of {progress.totalQuestions} main
                        questions completed</p>
                        <div className="mt-3 flex gap-1.5" role="progressbar" aria-label="Main questions answered" aria-valuemin={0} aria-valuemax={total} aria-valuenow={progress.answeredQuestions}>{Array.from({length: total}, (_, index) => <span key={index} className={"h-2 flex-1 rounded-full " + (index < progress.answeredQuestions ? "bg-[#2767e9]" : "bg-[#e5eaf3]")}/>)}</div>
                    </>}
                    <button type="button" className={`${secondary} mt-6 inline-flex items-center gap-2`}
                            disabled={!terminable} onClick={() => setConfirmEnd(true)}><LogOut size={18}
                                                                                               aria-hidden="true"/> End
                        interview
                    </button>
                  </div>
                  <div className={panel}><h2 className="font-bold">Your performance</h2><p className="mt-1 text-sm text-slate-500">Insights after your interview</p><div className="mt-5 space-y-4">{["Communication", "Technical skills", "Problem solving", "Confidence"].map(label => <div key={label} className="flex justify-between text-sm"><span className="text-slate-600">{label}</span><span className="text-slate-400">–</span></div>)}</div></div>
                  <div className="rounded-2xl border border-[#e4e9fa] bg-[#f0f4ff] p-6"><h2 className="flex items-center gap-2 font-bold text-[#2963ce]"><Sparkles size={18}/> Keep in mind</h2><p className="mt-3 text-sm leading-6 text-[#637299]">There are no perfect answers. Focus on sharing your experience clearly and honestly.</p></div>
                  <div className={panel}><h2 className="flex items-center gap-2 font-bold"><Headphones size={18} className="text-[#2767e9]"/> Need help?</h2><p className="mt-2 text-sm text-slate-500">Having technical difficulties? Check your interview status.</p><button type="button" className={secondary + " mt-4 w-full"} disabled={busy !== null || speechBusy || uploadState.busy} onClick={() => void check()}>Check status</button></div>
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

function CandidatePreview({stream}: {stream: MediaStream}) {
    const video = useRef<HTMLVideoElement>(null);
    useEffect(() => {
        const element = video.current;
        if (!element) return;
        element.srcObject = stream;
        return () => { element.srcObject = null; };
    }, [stream]);
    return <video ref={video} autoPlay playsInline muted aria-label="Live local camera preview" className="absolute right-4 top-4 h-24 w-36 rounded-xl border-2 border-white bg-slate-900 object-cover shadow-lg"/>;
}
