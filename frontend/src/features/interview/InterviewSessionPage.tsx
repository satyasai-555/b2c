import {useCallback, useEffect, useRef, useState} from "react";
import {Link, useLocation} from "react-router";
import {ArrowRight, Bot, BriefcaseBusiness, ChartNoAxesColumnIncreasing, Clock3, Headphones, Lightbulb, LogOut, NotebookPen, ShieldCheck, Sparkles, X} from "lucide-react";
import {useKeycloak} from "../../components/auth/KeycloakProvider";
import InterviewHeader from "../../components/layout/InterviewHeader";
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
import {RecordingUpload, initialUpload, uploadsVerified} from "./recording/recordingUpload";
import {useInterviewCapture} from "./recording/useInterviewCapture";
import type {ExecutionSnapshot} from "./interviewExecution";
import type {InterviewAnswerRequest, InterviewProgressResponse} from "./types/interviewSession";
import type {ReactNode} from "react";

const panel = "rounded-xl border border-[#cfe0ff] bg-white p-6";
const button = "rounded-xl bg-[#514eb2] px-7 py-3 font-semibold text-white disabled:cursor-not-allowed disabled:opacity-40";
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
    const [lastAnswer, setLastAnswer] = useState<{question: string; sequence: number; text: string} | null>(null);
    const [finishRequested, setFinishRequested] = useState(false);
    const [speechBusy, setSpeechBusy] = useState(false);
    const speechLock = useRef(false);
    const updateSpeechBusy = useCallback((value: boolean) => {
        speechLock.current = value;
        setSpeechBusy(value);
    }, []);
    const [error, setError] = useState("");
    const [confirmEnd, setConfirmEnd] = useState(false);
    const [showEnded, setShowEnded] = useState(false);
    const [now, setNow] = useState(() => Date.now());
    const request = useRef<AbortController | null>(null);
    const baseline = useRef<InterviewProgressResponse | null>(null);
    const initialChecked = useRef(false);
    const sent = useRef<InterviewAnswerRequest | null>(null);
    const dialog = useRef<HTMLDialogElement>(null);
    const endedDialog = useRef<HTMLDialogElement>(null);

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
    useEffect(() => {
        if (!checked || (!progress?.nextQuestionDecisionPending && !unresolved)) return;
        const timer = window.setTimeout(() => void check(), 5000);
        return () => window.clearTimeout(timer);
    }, [checked, progress?.nextQuestionDecisionPending, unresolved, check]);

    useEffect(() => {
        const result = capture.completed;
        if (!terminal || !result || upload.state.busy || upload.state.audio.phase !== "pending" || upload.state.video.phase !== "pending") return;
        void upload.run(interviewApiClient, id, result);
    }, [terminal, recording.phase, capture, upload, id]);
    useEffect(() => {
        if (uploadsVerified(uploadState)) capture.releaseUploaded();
    }, [uploadState, capture]);

    const completable = checked && completionReady(snapshot) && !busy && !speechBusy && !unresolved && captureSettled(recording.phase) && !uploadState.busy;
    const canFinish = checked && completionReady(snapshot) && !busy && !speechBusy && !unresolved && (recording.phase === "recording" || captureSettled(recording.phase));
    const answer = buildAnswer(progress, text);
    const canSubmit = checked && allowed && !unresolved && !busy && !speechBusy && recording.phase === "recording" && answer !== null;
    const terminable = checked && status !== undefined && canTerminate(status) && !busy && !speechBusy && recording.phase !== "acquiring" && recording.phase !== "stopping";
    useEffect(() => {
        if (!checked) return;
        if (status === "TERMINATED") capture.stop("terminated");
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
    useEffect(() => {
        if (showEnded) endedDialog.current?.showModal(); else endedDialog.current?.close();
    }, [showEnded]);

    async function submit() {
        if (!snapshot || !answer || !canSubmit || request.current || sent.current || speechLock.current || capture.state.phase !== "recording") return;
        const submittedQuestion = progress?.currentQuestion;
        const submittedText = text;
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
            if (next.allQuestionsAnswered && submittedQuestion) setLastAnswer({question: submittedQuestion.question, sequence: submittedQuestion.sequenceNumber, text: submittedText});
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
            setShowEnded(true);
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
        if (!finishRequested || !completable) return;
        setFinishRequested(false);
        void complete();
    }, [finishRequested, completable]);

    function finish() {
        if (!canFinish || finishRequested) return;
        if (recording.phase === "recording") {
            setFinishRequested(true);
            capture.stop("answered");
        } else void complete();
    }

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
            setShowEnded(true);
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

    const q = checked && allowed && !progress?.nextQuestionDecisionPending && !unresolved ? progress?.currentQuestion : null;
    const time = elapsedLabel(snapshot?.session.startedAt ?? null, now);
    const title = snapshot?.session.targetRole || (snapshot?.session.interviewType === "JD_BASED" ? "JD Based interview" : "Your interview");
    const recordingStarted = recording.phase === "recording";
    const canStart = !!handoff && checked && allowed && active && !busy && !unresolved && !progress?.allQuestionsAnswered && !progress?.nextQuestionDecisionPending && recording.phase === "idle";
    const startRecording = () => {
        if (canStart && !request.current && !speechLock.current) void capture.start(handoff?.microphoneDeviceId ?? null, handoff?.cameraDeviceId ?? null);
    };
    const total = progress?.totalQuestions ?? snapshot?.session.totalQuestions ?? 5;
    const current = Math.min(total, (progress?.answeredQuestions ?? 0) + (progress?.allQuestionsAnswered ? 0 : 1));
    return <div className="min-h-screen bg-[#f7f9fd] text-[#172b70]">
        <InterviewHeader/>
        <main className="mx-auto max-w-[1920px] px-4 py-5 lg:px-6">
            <div className="grid items-start gap-5 lg:grid-cols-[minmax(280px,22%)_minmax(0,1fr)_minmax(280px,23%)]">
                <aside className={`${panel} flex flex-col gap-7`}>
                    <div><h2 className="flex items-center gap-3 text-2xl font-bold"><Sparkles className="text-[#3975ff]" size={30}/> AI Interview</h2><p className="mt-5 text-base leading-7 text-[#4565ad]">Answer the questions below.<br/>Our AI will assess your responses based on the job requirements.</p></div>
                    <div className="space-y-5">
                        <InfoRow icon={<BriefcaseBusiness size={24}/>} label="Job role" value={title}/>
                        <InfoRow icon={<Bot size={24}/>} label="Interview type" value="AI powered"/>
                        <InfoRow icon={<Clock3 size={24}/>} label="Duration" value="~ 10–15 mins"/>
                        <InfoRow icon={<NotebookPen size={24}/>} label="Questions" value={`${total} questions`}/>
                    </div>
                    <div className="mt-2 rounded-xl border border-[#cfe0ff] bg-[#eaf4ff] p-5"><h3 className="flex items-center gap-3 font-semibold text-[#0064ca]"><Lightbulb size={22} className="text-[#2ab6ff]"/> Quick tips</h3><ul className="mt-4 list-disc space-y-3 pl-8 text-sm leading-6 text-[#4565ad]"><li>Speak clearly and at a normal pace.</li><li>Be honest and share real examples.</li><li>You can take a short break anytime.</li></ul></div>
                    <div className="mt-auto border-t border-[#cfe0ff] pt-5 text-sm text-[#4565ad]"><p className="flex items-start gap-3"><ShieldCheck size={22} className="shrink-0"/><span><strong>Your privacy matters</strong><br/>This session is secure and confidential.</span></p></div>
                </aside>
                <section className={`${panel} min-w-0 overflow-hidden`} aria-busy={busy !== null}>
                    <div className="mb-5 flex items-center justify-between"><span className="inline-flex items-center gap-2 text-sm font-semibold text-[#008d8d]"><span className="h-3 w-3 rounded-full bg-[#24c7a4]"/> Live</span><span className="inline-flex items-center gap-2 text-lg font-semibold"><Clock3 size={20}/> {time}</span></div>
                    <div className="relative grid min-h-[300px] place-items-center overflow-hidden rounded-xl bg-linear-to-br from-[#d9eaff] via-[#e6f3ff] to-[#d2e3ff]">
                        <div className="absolute -left-12 -top-16 h-44 w-44 rounded-full bg-white/20"/><div className="absolute -bottom-20 right-5 h-52 w-52 rounded-full bg-blue-400/10"/>
                        <div aria-hidden="true" className="relative grid h-36 w-36 place-items-center rounded-full border-[10px] border-[#79abef] bg-[#26376f] shadow-xl">
                            <div className="absolute -left-4 top-12 h-12 w-5 rounded-xl bg-[#4085df]"/><div className="absolute -right-4 top-12 h-12 w-5 rounded-xl bg-[#4085df]"/>
                            <div className="relative flex h-16 w-24 items-center justify-center gap-7 rounded-[2rem] bg-[#1b295a]"><span className="h-4 w-3 rounded-full bg-[#85c7ff]"/><span className="h-4 w-3 rounded-full bg-[#85c7ff]"/><span className="absolute bottom-2 h-2 w-8 rounded-b-full border-b-[3px] border-[#85c7ff]"/></div>
                        </div>
                        {recording.preview && <CandidatePreview stream={recording.preview}/>}
                    </div>
                    {!recordingStarted && <div className="my-6 text-center"><p className="text-sm font-semibold text-[#3572e7]">AI Interviewer</p><h2 className="mt-2 text-xl font-semibold">Hi! I'm your AI interviewer.</h2><p className="mt-2 text-sm text-[#4565ad]">I'll ask you a few questions about your experience. Take your time and answer naturally.</p></div>}
                    {error &&
                        <div role="alert" className="my-4 rounded-xl bg-red-50 p-4 text-sm text-red-800">{error}
                            {!busy && <button type="button" className="ml-3 font-semibold underline" onClick={() => void check()}>Retry loading</button>}
                        </div>}
                    {busy && <p role="status"
                                className="my-4 text-sm">{busy === "check" ? "Loading your interview…" : busy === "answer" ? "Submitting your answer and determining the next question…" : busy === "complete" ? "Completing your interview…" : "Terminating interview…"}</p>}
                    {checked && status === "TERMINATED" &&
                        <p role="status">This interview has been terminated. No evaluation is generated.</p>}
                    {checked && status === "COMPLETED" && !showEnded && <div className="rounded-xl border border-[#cfe0ff] p-5 space-y-3"><h3
                        className="text-lg font-bold">Interview completed</h3><p className="text-sm">Your answers have been saved.</p>
                        {captureSettled(recording.phase) && !uploadState.busy && !busy &&
                            <Link className="inline-block rounded-xl bg-[#534db6] px-5 py-3 font-semibold text-white"
                                  to={evaluationUrl(id)} onClick={event => {
                                if (request.current || upload.state.busy) event.preventDefault();
                            }}>Continue to evaluation</Link>}</div>}
                    {checked && (progress?.allQuestionsAnswered || (status === "COMPLETED" && showEnded)) && lastAnswer &&
                        <div className="mt-5 rounded-xl border border-[#cfe0ff] p-5"><span className="rounded-full bg-[#eaf1ff] px-3 py-1 text-xs text-[#3068e6]">Question {lastAnswer.sequence} of {total}</span><h2 className="my-6 text-2xl font-bold leading-9">{lastAnswer.question}</h2><div className="rounded-xl border border-[#cfe0ff] bg-[#f5faff] p-4"><p className="text-xs font-semibold text-[#4565ad]">Live transcript</p><p className="mt-2 min-h-10 whitespace-pre-wrap text-sm">{lastAnswer.text}</p></div></div>}
                    {checked && progress?.allQuestionsAnswered && !lastAnswer && <p className="my-6 rounded-xl border border-[#cfe0ff] p-5 font-semibold">All questions answered. Finish your interview when ready.</p>}
                    {checked && active && !allowed && !progress?.allQuestionsAnswered &&
                        <p role="status" className="my-4 text-sm">This interview was not opened through a fresh
                            Ready-screen handoff, or its state has changed. Automatic resumption is disabled. Contact support
                            or terminate it explicitly.</p>}
                    {checked && active && progress?.nextQuestionDecisionPending &&
                        <p role="status" className="my-4 text-sm">The next question is being determined. Do not submit again.</p>}
                    {unresolved && !busy && !progress?.allQuestionsAnswered &&
                        <p role="alert" className="my-4 text-sm">The previous submission is not confirmed. Do not resend;
                            contact support or explicitly terminate the interview.</p>}
                    {recording.phase === "idle" && !terminal && <div className="my-6 rounded-xl border border-[#dbe9ff] bg-[#f4f8ff] p-5 text-center"><p className="font-semibold">Ready when you are</p><p className="mt-2 text-sm text-slate-500">Recording will start when you select Start Interview.</p><button type="button" className={button + " mt-5"} disabled={!canStart} onClick={startRecording}>Start Interview</button></div>}
                    {recording.phase === "acquiring" && <p role="status" className="my-4 text-sm">Waiting for camera and microphone permissions… <button type="button" className="font-semibold text-blue-700 underline" onClick={() => capture.cancelAcquisition()}>Cancel</button></p>}
                    {recording.error && <p role="alert" className="my-4 rounded-xl bg-red-50 p-4 text-sm text-red-800">{recording.error}</p>}
                    {q && recordingStarted && <form className="mt-5 rounded-xl border border-[#cfe0ff] p-5" onSubmit={event => {
                        event.preventDefault();
                        void submit();
                    }}>
                        <span className="rounded-full bg-[#eaf1ff] px-3 py-1 text-xs text-[#3068e6]">Question {q.sequenceNumber} of {progress?.totalQuestions}{q.followUp ? " · Follow-up" : ""}</span>
                        <h2 className="my-6 whitespace-pre-wrap break-words text-2xl font-bold leading-9">{q.question}</h2>
                        {recording.phase === "recording" &&
                            <SpeechControls key={q.answerToken} sessionId={id} elapsed={time} autoStart
                                            acquireMicrophone={() => capture.cloneMicrophone()} answer={text}
                                            onAnswer={setText} onBusy={updateSpeechBusy}/>}
                        <div className="mt-4 rounded-xl border border-[#cfe0ff] bg-[#f5faff] p-4"><p className="text-xs font-semibold text-[#4565ad]">Live transcript</p><p className="mt-2 min-h-10 whitespace-pre-wrap text-sm text-[#172b70]">{text || "Your answer will appear here as you speak."}</p></div>
                    </form>}
                    {(recordingStarted || (checked && progress?.allQuestionsAnswered)) && <div className="mt-5 flex items-center justify-between gap-3 border-t border-[#e5efff] pt-5">{!progress?.allQuestionsAnswered && <button type="button" className={secondary + " inline-flex items-center gap-2"} disabled={!terminable} onClick={() => setConfirmEnd(true)}><LogOut size={18}/> End interview</button>}<button type="button" className={`${button} ml-auto inline-flex items-center gap-2`} disabled={progress?.allQuestionsAnswered ? !canFinish || finishRequested : !canSubmit} onClick={() => progress?.allQuestionsAnswered ? finish() : void submit()}>{progress?.allQuestionsAnswered ? "Finish Interview" : "Next question"} <ArrowRight size={18}/></button></div>}
                    <div className="mt-6 flex flex-wrap items-center gap-3">
                        {status && ["COMPLETED", "TERMINATED"].includes(status) && checked && recording.phase !== "stopping" && recording.phase !== "recording" && !uploadState.busy &&
                            <Link to="/" className="font-semibold text-brand underline">Return home</Link>}
                    </div>
                </section>
                <aside className="space-y-5">
                  <div className={panel}>
                    <h2 className="text-xl font-bold">Question progress <span className="float-right text-base text-[#2758d7]">{current} / {total}</span></h2>
                    <div className="mt-6 flex gap-1.5" role="progressbar" aria-label="Main questions answered" aria-valuemin={0} aria-valuemax={total} aria-valuenow={progress?.answeredQuestions ?? 0}>{Array.from({length: total}, (_, index) => <span key={index} className={"h-2.5 flex-1 rounded-full " + (index < current ? "bg-[#4078ff]" : "bg-[#e8eef8]")}/>)}</div>
                  </div>
                  <div className={panel}><div className="rounded-xl border border-[#cfe0ff] p-4"><h2 className="flex items-center gap-3 text-lg font-bold"><ChartNoAxesColumnIncreasing size={22} className="text-[#3975ff]"/> Your performance (so far)</h2><div className="mt-6 space-y-6">{["Communication", "Problem solving", "Technical knowledge", "Overall impression"].map(label => <div key={label}><div className="flex justify-between text-sm font-semibold text-[#4565ad]"><span>{label}</span><span>–</span></div><div className="mt-3 h-2.5 rounded-full bg-[#e2eaf6]"/></div>)}</div></div></div>
                  <div className="rounded-xl border border-[#cfe0ff] bg-[#eaf4ff] p-5"><h2 className="flex items-center gap-3 font-bold text-[#0064ca]"><span className="text-2xl text-amber-400">★</span> Keep in mind</h2><p className="mt-3 pl-9 text-sm leading-6 text-[#4565ad]">There’s no right or wrong answer. We’re looking for your thought process, problem solving approach and how you communicate your ideas.</p></div>
                  <div className="rounded-xl border border-[#cfe0ff] bg-[#f5faff] p-5"><h2 className="flex items-center gap-3 text-lg font-bold"><Headphones size={22} className="text-[#3975ff]"/> Need help?</h2><p className="mt-3 pl-9 text-sm leading-6 text-[#4565ad]">If you face any issues, contact our support team.</p></div>
                </aside>
            </div>
        </main>
        <dialog ref={endedDialog} onCancel={event => {event.preventDefault(); setShowEnded(false);}} className="m-auto w-[min(92vw,720px)] rounded-3xl border border-[#cfe0ff] bg-white p-6 text-[#172b70] shadow-2xl backdrop:bg-slate-900/40 sm:p-12">
            <div className="flex items-start justify-between"><span className="grid h-16 w-16 place-items-center rounded-2xl border border-[#cfe0ff] bg-[#eaf4ff] text-[#3975ff]"><LogOut size={28}/></span><button type="button" aria-label="Close" className="p-2 text-[#4565ad]" onClick={() => setShowEnded(false)}><X size={28}/></button></div>
            <h2 className="mt-10 text-3xl font-bold sm:text-4xl">Interview ended</h2>
            <p className="mt-3 text-lg text-[#4565ad]">{status === "TERMINATED" ? "This interview ended before completion." : "Your recorded answers are ready for review."}</p>
            <div className="mt-9 rounded-xl border border-[#cfe0ff] bg-[#f5faff] p-6"><div className="flex items-center justify-between gap-3"><div><h3 className="text-lg font-bold">{title}</h3><p className="mt-1 text-[#4565ad]">Session ended</p></div><span className="inline-flex items-center gap-2 font-semibold text-[#4565ad]"><Clock3 size={20}/>{time}</span></div><p className="mt-5 border-t border-[#dce8fa] pt-5 leading-7 text-[#4565ad]">{status === "TERMINATED" ? "No interview report is generated when an interview ends early." : "Your recorded answers are ready for review in the interview report."}</p></div>
            {status === "TERMINATED" ? <Link to="/" className="mt-9 flex w-full items-center justify-center gap-3 rounded-xl bg-[#514eb2] px-6 py-5 text-lg font-bold text-white">Return home <ArrowRight size={22}/></Link> : <Link to={evaluationUrl(id)} aria-disabled={uploadState.busy} onClick={event => {if (uploadState.busy) event.preventDefault();}} className={`mt-9 flex w-full items-center justify-center gap-3 rounded-xl bg-[#514eb2] px-6 py-5 text-lg font-bold text-white ${uploadState.busy ? "cursor-wait opacity-50" : ""}`}><LogOut size={22}/> {uploadState.busy ? "Preparing interview report…" : "View interview report"}</Link>}
        </dialog>
        <dialog ref={dialog} onCancel={event => {
            event.preventDefault();
            setConfirmEnd(false);
        }} className="m-auto w-[min(92vw,720px)] rounded-3xl border border-[#cfe0ff] bg-white p-6 text-[#172b70] shadow-2xl backdrop:bg-slate-900/40 sm:p-12">
            <div className="flex items-start justify-between"><span className="grid h-16 w-16 place-items-center rounded-2xl border border-[#cfe0ff] bg-[#eaf4ff] text-[#3975ff]"><LogOut size={28}/></span><button type="button" aria-label="Close" className="p-2 text-[#4565ad]" onClick={() => setConfirmEnd(false)}><X size={28}/></button></div>
            <h2 className="mt-10 text-3xl font-bold sm:text-4xl">End interview?</h2>
            <p className="mt-3 text-lg text-[#4565ad]">Your interview will end before completion.</p>
            <div className="mt-9 rounded-xl border border-[#cfe0ff] bg-[#f5faff] p-6"><div className="flex items-center justify-between gap-3"><div><h3 className="text-lg font-bold">{title}</h3><p className="mt-1 text-[#4565ad]">Interview in progress</p></div><span className="inline-flex items-center gap-2 font-semibold text-[#4565ad]"><Clock3 size={20}/>{time}</span></div><p className="mt-5 border-t border-[#dce8fa] pt-5 leading-7 text-[#4565ad]">Ending early is permanent. No interview report will be generated.</p></div>
            <div className="mt-9 flex flex-wrap gap-3"><button type="button" className={secondary + " flex-1"} onClick={() => setConfirmEnd(false)}>Keep interview</button><button type="button" className="flex-1 rounded-xl bg-[#514eb2] px-6 py-4 font-bold text-white disabled:opacity-40" disabled={!terminable} onClick={() => void terminate()}>End interview</button></div>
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
    return <div className="absolute right-4 top-4 overflow-hidden rounded-xl border-4 border-white shadow-lg"><video ref={video} autoPlay playsInline muted aria-label="Live local camera preview" className="h-36 w-48 bg-slate-900 object-cover xl:h-48 xl:w-64"/><span className="absolute bottom-2 left-2 rounded bg-slate-900/70 px-2 py-1 text-xs text-white">Candidate (You)</span></div>;
}

function InfoRow({icon, label, value}: {icon: ReactNode; label: string; value: string}) {
    return <div className="flex items-center gap-4"><span className="grid h-14 w-14 shrink-0 place-items-center rounded-full bg-[#eaf4ff] text-[#3268cf]">{icon}</span><div><h3 className="font-bold">{label}</h3><p className="mt-1 text-sm text-[#4565ad]">{value}</p></div></div>;
}
