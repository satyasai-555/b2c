import { useEffect, useRef, useState } from "react";
import { Mic } from "lucide-react";
import "./interview-speech.css";
import { interviewApiClient } from "../../../services/interviewApiClient";
import { mergeFinalTranscript, renewalDelay, SPEECH_LOCALE, SpeechOperationGate, verifySpeechToken, withDeadline } from "./speechSession";
import type { SpeechTokenResponse } from "../types/interviewRecording";

type Props = {
    sessionId: string;
    elapsed: string;
    acquireMicrophone: () => MediaStream;
    answer: string;
    onAnswer: (value: string) => void;
    onBusy: (busy: boolean) => void;
    autoStart?: boolean;
};
type Mode = "idle" | "starting" | "listening" | "stopping";
const REQUEST_TIMEOUT = 20_000;

export default function SpeechControls({ sessionId, elapsed, acquireMicrophone, answer, onAnswer, onBusy, autoStart = false }: Props) {
    const [mode, setMode] = useState<Mode>("idle");
    const [error, setError] = useState("");
    const [partial, setPartial] = useState("");
    const gate = useRef(new SpeechOperationGate());
    const cleanup = useRef<(() => void) | null>(null);
    const stopAction = useRef<(() => Promise<void>) | null>(null);
    const currentAnswer = useRef(answer);
    const busyCallback = useRef(onBusy);
    busyCallback.current = onBusy;
    currentAnswer.current = answer;

    function finish(operation: AbortController, message = "") {
        if (!gate.current.finish(operation)) return;
        const close = cleanup.current; cleanup.current = null; stopAction.current = null;
        try { close?.(); } catch { /* cleanup only */ }
        setMode("idle"); setPartial(""); setError(message); busyCallback.current(false);
    }
    useEffect(() => () => {
        gate.current.cancel();
        const close = cleanup.current; cleanup.current = null; stopAction.current = null;
        try { close?.(); } catch { /* cleanup only */ }
        busyCallback.current(false);
    }, []);

    function begin(next: Mode): AbortController | null {
        const operation = gate.current.begin();
        if (operation) { busyCallback.current(true); setMode(next); setError(""); setPartial(""); }
        return operation;
    }
    async function token(operation: AbortController): Promise<SpeechTokenResponse> {
        const value = await withDeadline(interviewApiClient.getSpeechToken(sessionId, operation.signal), operation.signal, REQUEST_TIMEOUT);
        operation.signal.throwIfAborted();
        return verifySpeechToken(value);
    }

    async function listen() {
        const operation = begin("starting");
        if (!operation) return;
        try {
            // Load browser SDK only after a user action (React Router SSR safe).
            const sdk = await withDeadline(import("microsoft-cognitiveservices-speech-sdk"), operation.signal, REQUEST_TIMEOUT);
            if (!gate.current.owns(operation)) return;
            // Clone the session recorder's microphone; the SDK may close this clone.
            const stream = acquireMicrophone();
            cleanup.current = () => stream.getTracks().forEach(t => t.stop());
            const credentials = await token(operation);
            if (!gate.current.owns(operation)) return;
            sdk.Recognizer.enableTelemetry(false);
            const config = sdk.SpeechConfig.fromAuthorizationToken(credentials.token, credentials.region);
            config.speechRecognitionLanguage = SPEECH_LOCALE;
            const audio = sdk.AudioConfig.fromStreamInput(stream);
            cleanup.current = () => { try { audio.close(); } finally { stream.getTracks().forEach(t => t.stop()); } };
            const recognizer = new sdk.SpeechRecognizer(config, audio);
            let timer: ReturnType<typeof setTimeout> | undefined;
            let stopping = false;
            const close = cleanup.current;
            cleanup.current = () => {
                clearTimeout(timer);
                try { recognizer.close(); } catch { /* cleanup only */ }
                try { close?.(); } catch { /* cleanup only */ }
            };
            const fail = () => finish(operation, "Speech recognition stopped. Use the microphone button to continue your answer.");
            const schedule = (value: SpeechTokenResponse) => {
                if (!gate.current.owns(operation) || stopping) return;
                timer = setTimeout(async () => {
                    try {
                        const renewed = await token(operation);
                        if (!gate.current.owns(operation) || stopping) return;
                        if (renewed.region !== credentials.region) throw new Error("Speech region changed.");
                        recognizer.authorizationToken = renewed.token;
                        schedule(renewed);
                    } catch { if (!stopping) fail(); }
                }, renewalDelay(value));
            };
            recognizer.recognizing = (_sender, event) => {
                if (gate.current.owns(operation)) setPartial(event.result.text);
            };
            recognizer.recognized = (_sender, event) => {
                if (!gate.current.owns(operation) || event.result.reason !== sdk.ResultReason.RecognizedSpeech) return;
                const next = mergeFinalTranscript(currentAnswer.current, event.result.text);
                if (next === null) { finish(operation, "The answer length limit was reached. The last segment was not added."); return; }
                currentAnswer.current = next; onAnswer(next); setPartial("");
            };
            recognizer.canceled = () => { if (!stopping) fail(); };
            recognizer.sessionStopped = () => { if (!stopping) finish(operation); };
            for (const track of stream.getAudioTracks()) track.addEventListener("ended", fail, { once: true });
            stopAction.current = async () => {
                if (stopping || !gate.current.owns(operation)) return;
                stopping = true; clearTimeout(timer); setMode("stopping"); busyCallback.current(true);
                try {
                    await withDeadline(new Promise<void>((resolve, reject) => recognizer.stopContinuousRecognitionAsync(resolve, () => reject(new Error("Stop failed.")))), operation.signal, REQUEST_TIMEOUT);
                    finish(operation);
                } catch { fail(); }
            };
            await withDeadline(new Promise<void>((resolve, reject) => recognizer.startContinuousRecognitionAsync(resolve, () => reject(new Error("Start failed.")))), operation.signal, REQUEST_TIMEOUT);
            if (!gate.current.owns(operation)) return;
            setMode("listening"); busyCallback.current(false); schedule(credentials);
        } catch { finish(operation, "Unable to start speech recognition. Check microphone permissions."); }
    }

    useEffect(() => {
        if (autoStart) void listen();
        // A new question mounts a new component; recognition starts once for that question.
    }, [autoStart]);

    function stop() {
        if (mode === "listening") { void stopAction.current?.(); return; }
        // Explicit cancellation while loading; close all acquired resources.
        gate.current.cancel();
        const close = cleanup.current; cleanup.current = null; stopAction.current = null;
        try { close?.(); } catch { /* cleanup only */ }
        setMode("idle"); setPartial(""); busyCallback.current(false);
    }

    return <div className="my-4 rounded-xl border border-[#cfe0ff] bg-[#f5faff] p-5">
        <div className="flex items-center gap-4">
            <button type="button" aria-label={mode === "listening" ? "Stop microphone transcription" : "Retry microphone transcription"} disabled={mode === "starting" || mode === "stopping"} onClick={() => mode === "listening" ? stop() : void listen()} className="grid h-16 w-16 shrink-0 place-items-center rounded-full bg-[#4078ff] text-white disabled:opacity-60"><Mic size={26}/></button>
            <div className="min-w-0 flex-1"><p className="text-sm font-bold">• Recording answer · {elapsed}</p><p className="mt-1 text-xs">Microphone on · Your answer is being captured.</p></div>
            <div aria-hidden="true" className="interview-wave flex h-9 shrink-0 items-center gap-1">{[7, 13, 20, 29, 33, 25, 17, 9, 6].map((height, i) => <span key={i} style={{height, animationDelay: `${i * -0.11}s`}} className="interview-wave-bar w-1 rounded-full bg-[#4078ff]"/>)}</div>
        </div>
        {partial && <p className="mt-3 break-words text-sm text-[#4565ad]" role="status">{partial}</p>}
        {error && <p role="alert" className="mt-3 text-sm text-red-800">{error} Use the microphone button to retry transcription.</p>}
    </div>;
}
