import { useEffect, useRef, useState } from "react";
import { interviewApiClient } from "../../../services/interviewApiClient";
import { mergeFinalTranscript, renewalDelay, SPEECH_LOCALE, SpeechOperationGate, verifySpeechToken, withDeadline } from "./speechSession";
import type { SpeechTokenResponse } from "../types/interviewRecording";

type Props = {
    sessionId: string;
    question: string;
    acquireMicrophone: () => MediaStream;
    answer: string;
    onAnswer: (value: string) => void;
    onBusy: (busy: boolean) => void;
    autoStart?: boolean;
};
type Mode = "idle" | "starting" | "listening" | "stopping" | "playing";
const control = "rounded-lg border border-indigo-200 px-3 py-2 text-sm font-semibold disabled:opacity-40";
const REQUEST_TIMEOUT = 20_000;

export default function SpeechControls({ sessionId, question, acquireMicrophone, answer, onAnswer, onBusy, autoStart = false }: Props) {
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
            const fail = () => finish(operation, "Speech recognition stopped. Start speaking again to continue your answer.");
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
                stopping = true; clearTimeout(timer); setMode("stopping");
                try {
                    await withDeadline(new Promise<void>((resolve, reject) => recognizer.stopContinuousRecognitionAsync(resolve, () => reject(new Error("Stop failed.")))), operation.signal, REQUEST_TIMEOUT);
                    finish(operation);
                } catch { fail(); }
            };
            await withDeadline(new Promise<void>((resolve, reject) => recognizer.startContinuousRecognitionAsync(resolve, () => reject(new Error("Start failed.")))), operation.signal, REQUEST_TIMEOUT);
            if (!gate.current.owns(operation)) return;
            setMode("listening"); schedule(credentials);
        } catch { finish(operation, "Unable to start speech recognition. Check microphone permissions and retry."); }
    }

    useEffect(() => {
        if (autoStart) void listen();
        // A new question mounts a new component; recognition starts once for that question.
    }, [autoStart]);

    async function play() {
        const operation = begin("playing");
        if (!operation) return;
        try {
            const sdk = await withDeadline(import("microsoft-cognitiveservices-speech-sdk"), operation.signal, REQUEST_TIMEOUT);
            const credentials = await token(operation);
            sdk.Recognizer.enableTelemetry(false);
            const config = sdk.SpeechConfig.fromAuthorizationToken(credentials.token, credentials.region);
            config.speechSynthesisLanguage = SPEECH_LOCALE;
            config.speechSynthesisOutputFormat = sdk.SpeechSynthesisOutputFormat.Riff24Khz16BitMonoPcm;
            // Null output suppresses SDK speaker playback; we own the audio element and its lifecycle.
            const synth = new sdk.SpeechSynthesizer(config, null);
            cleanup.current = () => { try { synth.close(); } catch { /* cleanup only */ } };
            const data = await withDeadline(new Promise<ArrayBuffer>((resolve, reject) => {
                synth.speakTextAsync(question, result => {
                    if (result.reason === sdk.ResultReason.SynthesizingAudioCompleted && result.audioData.byteLength) resolve(result.audioData);
                    else reject(new Error("Synthesis failed."));
                }, () => reject(new Error("Synthesis failed.")));
            }), operation.signal, 60_000);
            operation.signal.throwIfAborted();
            cleanup.current?.(); cleanup.current = null;
            const url = URL.createObjectURL(new Blob([data], { type: "audio/wav" }));
            const player = new Audio(url);
            cleanup.current = () => {
                try { player.onended = null; player.onerror = null; player.pause(); player.removeAttribute("src"); player.load(); }
                finally { URL.revokeObjectURL(url); }
            };
            await withDeadline(new Promise<void>((resolve, reject) => {
                player.onended = () => resolve(); player.onerror = () => reject(new Error("Playback failed."));
                void player.play().catch(reject);
            }), operation.signal, 180_000);
            finish(operation);
        } catch { finish(operation, "Unable to play this question. Read the question on screen and try again if needed."); }
    }

    function stop() {
        if (mode === "listening") { void stopAction.current?.(); return; }
        // Explicit cancellation while loading or playing; close all acquired resources.
        gate.current.cancel();
        const close = cleanup.current; cleanup.current = null; stopAction.current = null;
        try { close?.(); } catch { /* cleanup only */ }
        setMode("idle"); setPartial(""); busyCallback.current(false);
    }

    return <div className="my-4 space-y-2 rounded-xl bg-indigo-50 p-3">
        <p className="text-xs text-slate-600">Speech recognition sends microphone audio to Azure Speech. Reading aloud sends the question text to Azure Speech.</p>
        <div className="flex flex-wrap gap-2">
            <button type="button" className={control} disabled={mode !== "idle"} onClick={() => void play()}>Read question aloud</button>
            <button type="button" className={control} disabled={mode !== "idle"} onClick={() => void listen()}>Start speaking</button>
            {mode !== "idle" && <button type="button" className={control} disabled={mode === "stopping"} onClick={stop}>{mode === "listening" ? "Stop speaking" : "Cancel speech"}</button>}
        </div>
        <p className="text-xs" role="status">{mode === "listening" ? "Listening…" : mode === "starting" ? "Connecting to Azure Speech…" : mode === "stopping" ? "Finishing transcription…" : mode === "playing" ? "Reading question…" : "Select Start speaking and answer aloud. Review the transcript before submitting."}</p>
        {partial && <p className="break-words text-sm text-slate-600">{partial}</p>}
        {error && <p role="alert" className="text-sm text-red-800">{error}</p>}
    </div>;
}
