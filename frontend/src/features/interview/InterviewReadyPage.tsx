import {useEffect, useRef, useState} from "react";
import {Link, useLocation, useNavigate} from "react-router";
import {
    BriefcaseBusiness,
    Camera,
    Check,
    Clock3,
    Lightbulb,
    MessageCircle,
    Mic,
    ShieldCheck,
    Sparkles,
    VolumeX,
    Wifi,
} from "lucide-react";

import {useMicrophoneTest} from "../../hooks/useMicrophoneTest";
import InterviewHeader from "../../components/layout/InterviewHeader";
import {useCandidateSession} from "../../hooks/useCandidateSession";


import {useCameraTest} from "../../hooks/useCameraTest";
import {useKeycloak} from "../../components/auth/KeycloakProvider";
import {interviewApiClient} from "../../services/interviewApiClient";
import {keycloak} from "../../services/keycloak";
import InterviewNavigationGuard from "./safety/InterviewNavigationGuard";
import SessionLeaseNotice from "./safety/SessionLeaseNotice";
import {useSessionLease} from "./safety/useSessionLease";
import {prepareExecutionHandoff} from "./executionHandoff";
import {canStart, questionCountLabel, readSessionId, sessionUrl, startAction, verifiedStart} from "./readySession";
import {safeInterviewError, useReadySession} from "./useReadySession";

const panelClass = "rounded-2xl border border-[#dce3ef] bg-white";
export default function InterviewReadyPage() {
    const location = useLocation();
    const auth = useKeycloak();
    const {user} = useCandidateSession();
    const id = readSessionId(location.search);
    if (!id) return <main className="wrap py-16">
        <h1 className="heading">Configure your interview first</h1>
        <p className="subheading">A valid configured interview session is required.</p>
        <Link to="/interview/setup" className="primary mt-6">Go to interview setup</Link>
    </main>;
    if (!auth.ready || !auth.authenticated || !auth.subject) return <main className="wrap py-16">
        <h1 className="heading">Interview readiness</h1>
        <p role="status">{auth.ready ? "Sign in with your candidate account to continue." : "Checking authentication…"}</p>
        <Link to="/" className="primary mt-6">Return home</Link>
    </main>;
    return <ReadyContent key={`${auth.subject}:${id}:${user?.candidateId ?? user?.email ?? ""}`} id={id}/>;
}

function ReadyContent({id}: { id: string }) {
    const navigate = useNavigate();
    const {session, loading, error, reload} = useReadySession(id);
    const microphone = useMicrophoneTest();
    const camera = useCameraTest();
    const [starting, setStarting] = useState(false);
    const [startError, setStartError] = useState("");
    const [needsStatusCheck, setNeedsStatusCheck] = useState(false);
    const request = useRef<AbortController | null>(null);
    const allowedNavigation = useRef<string | null>(null);
    const lease = useSessionLease(id);
    useEffect(() => () => request.current?.abort(), []);
    const testing = microphone.status === "testing";
    const requesting = microphone.status === "requesting";
    const eligible = lease.status === "held" && canStart(session?.status, testing && microphone.signalDetected,
        camera.status === "testing", starting || loading, needsStatusCheck);

    async function handleStart() {
        if (!eligible || request.current || !lease.held()) return;
        const subject = keycloak.tokenParsed?.sub;
        if (!subject) {
            setStartError("Candidate authentication is unavailable.");
            return;
        }
        const controller = new AbortController();
        request.current = controller;
        setStarting(true);
        setStartError("");
        try {
            const result = verifiedStart(await interviewApiClient.startSession(id, controller.signal), id);
            if (controller.signal.aborted) return;
            if (keycloak.tokenParsed?.sub !== subject) throw new Error("Candidate authentication changed.");
            const micId = microphone.deviceId || null, camId = camera.deviceId || null;
            microphone.stop();
            camera.stop();
            // Wait until the Ready lease is released before the execution route requests it.
            await lease.release();
            if (controller.signal.aborted || keycloak.tokenParsed?.sub !== subject) return;
            prepareExecutionHandoff(subject, id, result, micId, camId);
            const destination = sessionUrl(id);
            allowedNavigation.current = destination;
            navigate(destination, {replace: true});
        } catch (cause) {
            if (controller.signal.aborted) return;
            setStartError(safeInterviewError(cause));
            setNeedsStatusCheck(true);
        } finally {
            if (request.current === controller) request.current = null;
            if (!controller.signal.aborted) setStarting(false);
        }
    }

    if (loading || !session) return <main className="wrap py-16">
        <h1 className="heading">Interview readiness</h1>
        <p role={error ? "alert" : "status"}>{loading ? "Loading your interview…" : error}</p>
        {!loading && <button type="button" className="primary mt-6" onClick={reload}>Check session status</button>}
        <Link to="/" className="ml-4 underline">Return home</Link>
    </main>;
    if (!startAction(session.status)) return <main className="wrap py-16">
        <h1 className="heading">Interview readiness</h1>
        <p role="status">This interview is {session.status.replaceAll("_", " ").toLowerCase()}. It cannot be started
            from this screen.</p>
        {session.status === "START_FAILED" &&
            <p className="mt-2 text-sm text-muted">Use the session status page to end this session. Starting a failed
                session is not supported here.</p>}
        <button type="button" className="primary mt-6" onClick={reload}>Check session status</button>
        <Link to={sessionUrl(id)} className="ml-4 underline">View session status</Link>
    </main>;

    return (
        <div className="min-h-screen bg-white text-[#202052]">
            <InterviewNavigationGuard
                active={starting || needsStatusCheck || microphone.status === "requesting" || microphone.status === "testing" || camera.status === "requesting" || camera.status === "testing"}
                allow={allowedNavigation}/>
            <InterviewHeader/>

            <main className="wrap py-10 sm:py-12">
                <SessionLeaseNotice status={lease.status} retry={() => {
                    setNeedsStatusCheck(true);
                    lease.retry();
                }}/>
                <div className="mb-8 flex flex-wrap items-start justify-between gap-4">
                    <div>
                        <h1 className="text-3xl font-bold tracking-tight sm:text-4xl">
                            A moment to get ready.
                        </h1>

                        <p className="mt-3 text-sm leading-7 text-muted sm:text-base">
                            Settle in and test your microphone and camera.
                            Your practice interview is next.
                        </p>
                    </div>

                    <span className="rounded-full bg-slate-50 px-4 py-2 text-xs font-semibold text-muted">
            {session.status.replaceAll("_", " ")}
          </span>
                </div>

                <section
                    aria-label="Interview summary"
                    className={`${panelClass} mb-6 grid gap-6 p-6 sm:grid-cols-2 lg:grid-cols-4`}
                >
                    {[
                        {
                            icon: BriefcaseBusiness,
                            title: session.interviewType === "ROLE_BASED" ? session.targetRole : "Job description interview",
                            description: "Your interview",
                        },
                        {
                            icon: MessageCircle,
                            title: questionCountLabel(session.totalQuestions),
                            description: "One at a time",
                        },
                        {
                            icon: Clock3,
                            title: "Not estimated",
                            description: "Estimated duration",
                        },
                        {
                            icon: Sparkles,
                            title: `${session.selectedSkills.length} skills`,
                            description: "Selected for practice",
                        },
                    ].map(({icon: Icon, title, description}) => (
                        <div key={description} className="flex items-center gap-4">
              <span className="grid h-12 w-12 shrink-0 place-items-center rounded-xl bg-indigo-50 text-brand">
                <Icon size={23}/>
              </span>

                            <div>
                                <p className="font-bold">{title}</p>
                                <p className="mt-1 text-xs text-muted">{description}</p>
                            </div>
                        </div>
                    ))}
                </section>

                <div className="grid items-start gap-6 lg:grid-cols-[1.6fr_1fr]">
                    <section className={`${panelClass} p-6 sm:p-8`}>
                        <h2 className="text-xl font-bold">Voice interview setup</h2>

                        <div className="mt-5 flex items-center gap-3 rounded-xl border border-brand bg-violet-50 p-4">
                            <Mic size={22} className="shrink-0 text-brand"/>
                            <div><p className="text-sm font-semibold">Voice answers</p><p
                                className="mt-1 text-xs text-muted">Speak your responses during the interview.</p></div>
                            <Check size={18} className="ml-auto text-brand"/>
                        </div>

                        <div className="my-7 border-t border-[#edf0f7]"/>

                        <h2 className="text-xl font-bold">Test microphone</h2>

                        <p className="mt-2 text-sm leading-7 text-muted">
                            Testing asks for microphone permission. Test audio is not
                            recorded or submitted as an interview answer.
                        </p>

                        <div className="mb-3 mt-6 flex flex-wrap justify-between gap-2">
                            <label
                                htmlFor="microphone-device"
                                className="text-sm font-semibold"
                            >
                                Microphone
                            </label>

                            <span className="text-xs text-muted">
                Required for voice answers
              </span>
                        </div>

                        <select
                            id="microphone-device"
                            value={microphone.deviceId}
                            disabled={requesting || starting}
                            onChange={(event) =>
                                microphone.selectDevice(event.target.value)
                            }
                            className="w-full rounded-xl border border-[#dce3ef] bg-white px-4 py-4 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand/10"
                        >
                            <option value="">System default microphone</option>

                            {microphone.devices
                                .filter((device) => device.deviceId !== "default")
                                .map((device, index) => (
                                    <option key={device.deviceId} value={device.deviceId}>
                                        {device.label || `Microphone ${index + 1}`}
                                    </option>
                                ))}
                        </select>

                        <div className="mt-5 flex flex-col gap-5 sm:flex-row sm:items-center">
                            <button
                                type="button"
                                disabled={starting}
                                onClick={() => {
                                    if (testing || requesting) {
                                        microphone.stop();
                                    } else {
                                        void microphone.start();
                                    }
                                }}
                                className="shrink-0 rounded-xl border border-[#dce3ef] px-5 py-4 text-sm font-bold transition hover:border-brand hover:bg-violet-50"
                            >
                                {requesting
                                    ? "Cancel test"
                                    : testing
                                        ? "Stop testing"
                                        : "Test microphone"}
                            </button>

                            <div className="min-w-0 flex-1">
                                <div
                                    role="meter"
                                    aria-label="Microphone input level"
                                    aria-valuemin={0}
                                    aria-valuemax={100}
                                    aria-valuenow={microphone.level}
                                    className="flex gap-1"
                                >
                                    {Array.from({length: 24}, (_, index) => (
                                        <span
                                            key={index}
                                            className={`h-2 min-w-0 flex-1 rounded-full ${
                                                testing &&
                                                microphone.level > (index / 24) * 100
                                                    ? "bg-emerald-500"
                                                    : "bg-[#e2e8f3]"
                                            }`}
                                        />
                                    ))}
                                </div>

                                <p
                                    role="status"
                                    className="mt-3 text-xs leading-6 text-muted"
                                >
                                    {requesting
                                        ? "Allow microphone access in your browser."
                                        : testing
                                            ? "Speak to check your input level."
                                            : microphone.signalDetected
                                                ? "Audio input detected during your test."
                                                : "Your microphone is off."}
                                </p>
                            </div>
                        </div>

                        {microphone.error && (
                            <p
                                role="alert"
                                className="mt-5 rounded-xl bg-red-50 p-4 text-sm leading-6 text-red-700"
                            >
                                {microphone.error}
                            </p>
                        )}

                        <p className="mt-6 text-xs leading-6 text-muted">
                            Available microphones appear after permission is granted.
                            Changing the device stops the current test.
                        </p>
                        <div className="my-7 border-t border-[#edf0f7]"/>
                        <h2 className="flex items-center gap-2 text-xl font-bold"><Camera size={22}/> Test camera</h2>
                        <p className="mt-2 text-sm leading-7 text-muted">Check that your camera works. Preview video
                            stays on your device.</p>
                        <label htmlFor="camera-device" className="mt-5 block text-sm font-semibold">Camera</label>
                        <select id="camera-device" value={camera.deviceId}
                                disabled={starting || camera.status === "requesting"}
                                onChange={event => camera.selectDevice(event.target.value)}
                                className="mt-2 w-full rounded-xl border border-[#dce3ef] bg-white px-4 py-4 text-sm">
                            <option value="">System default camera</option>
                            {camera.devices.filter(d => d.deviceId !== "default" && d.deviceId !== "").map((device, i) =>
                                <option key={device.deviceId}
                                        value={device.deviceId}>{device.label || `Camera ${i + 1}`}</option>)}
                        </select>
                        <div className="mt-4 overflow-hidden rounded-xl bg-slate-100">
                            <video ref={camera.videoRef} muted playsInline autoPlay aria-label="Local camera preview"
                                   className="aspect-video w-full object-contain"/>
                        </div>
                        <button type="button" disabled={starting}
                                onClick={() => camera.status === "idle" ? void camera.start() : camera.stop()}
                                className="mt-4 rounded-xl border border-[#dce3ef] px-5 py-4 text-sm font-bold disabled:opacity-40">
                            {camera.status === "requesting" ? "Cancel camera test" : camera.status === "testing" ? "Stop camera test" : "Test camera"}
                        </button>
                        <p role="status"
                           className="mt-3 text-xs text-muted">{camera.status === "testing" ? "Camera preview active." : camera.status === "requesting" ? "Allow camera access in your browser." : "Camera is off."}</p>
                        {camera.error && <p role="alert" className="mt-3 text-sm text-red-700">{camera.error}</p>}
                    </section>

                    <aside className={`${panelClass} p-6 sm:p-8`}>
                        <h2 className="mb-6 text-xl font-bold">Before you begin</h2>

                        <div className="space-y-6">
                            {[
                                {
                                    icon: VolumeX,
                                    title: "Find a quiet spot",
                                    text: "Choose somewhere comfortable, with fewer distractions.",
                                },
                                {
                                    icon: Wifi,
                                    title: "Keep your connection steady",
                                    text: "Choose a time when you can practice without interruptions.",
                                },
                                {
                                    icon: Lightbulb,
                                    title: "Think of a project to share",
                                    text: "Be ready to explain your choices and the impact of your work.",
                                },
                            ].map(({icon: Icon, title, text}) => (
                                <div key={title} className="flex items-start gap-3">
                                    <Icon
                                        size={21}
                                        className="mt-0.5 shrink-0 text-brand"
                                    />

                                    <div>
                                        <h3 className="text-sm font-bold">{title}</h3>
                                        <p className="mt-2 text-sm leading-7 text-muted">
                                            {text}
                                        </p>
                                    </div>
                                </div>
                            ))}
                        </div>

                        <div className="mt-7 flex items-start gap-3 border-t border-[#edf0f7] pt-6">
                            <ShieldCheck size={22} className="shrink-0 text-cyan-600"/>

                            <div>
                                <h3 className="text-sm font-bold">Your privacy matters</h3>
                                <p className="mt-2 text-sm leading-7 text-muted">
                                    Nothing is being recorded on this screen. The microphone
                                    test only measures your input level locally. Camera preview is local too.
                                </p>
                            </div>
                        </div>
                    </aside>
                </div>

                <section
                    className={`${panelClass} mt-6 flex flex-col gap-6 p-6 sm:flex-row sm:items-center sm:justify-between`}
                >
                    <div className="flex items-start gap-4">
            <span className="grid h-12 w-12 shrink-0 place-items-center rounded-full bg-sky-50 text-sky-600">
              <Clock3 size={23}/>
            </span>

                        <div>
                            <h2 className="text-sm font-bold sm:text-base">
                                Device checks do not record your interview.
                            </h2>

                            <p className="mt-2 text-sm leading-7 text-muted">
                                After starting, you will be asked to agree to interview recording before answering
                                questions.
                            </p>
                        </div>
                    </div>

                    <div className="flex flex-col gap-3">
                        <button type="button" disabled={!eligible} onClick={() => void handleStart()}
                                className="min-h-14 shrink-0 rounded-xl bg-brand px-7 py-4 text-sm font-bold text-white hover:opacity-90 disabled:cursor-not-allowed disabled:opacity-40">
                            {starting ? "Starting interview…" : startAction(session.status)}
                        </button>
                        <p className="text-xs text-muted">Test both devices and speak into the microphone to enable this
                            action.</p>
                        {startError &&
                            <p role="alert" className="text-sm text-red-700">{startError} Check the session status
                                before attempting another start.</p>}
                        {needsStatusCheck &&
                            <button type="button" disabled={starting} className="underline text-sm" onClick={() => {
                                setNeedsStatusCheck(false);
                                setStartError("");
                                microphone.stop();
                                camera.stop();
                                reload();
                            }}>Check session status</button>}
                    </div>
                </section>
            </main>

            <footer
                className="wrap flex flex-wrap justify-between gap-3 border-t border-[#edf0f7] py-7 text-xs text-muted">
                <span>© {new Date().getFullYear()} WelHire. All rights reserved.</span>
                <Link to="/" className="hover:text-brand">
                    Back to home
                </Link>
            </footer>
        </div>
    );
}
