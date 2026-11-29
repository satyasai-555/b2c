import { useEffect, useRef } from "react";
import type { CaptureState } from "./interviewCapture";

type Props = { state: CaptureState; canStart: boolean; canStop: boolean; onStart: () => void; onStop: () => void; onCancel: () => void };
const control = "rounded-lg border border-indigo-200 px-3 py-2 text-sm font-semibold disabled:opacity-40";
export default function RecordingPanel({ state, canStart, canStop, onStart, onStop, onCancel }: Props) {
    const video = useRef<HTMLVideoElement>(null);
    useEffect(() => {
        const element = video.current;
        if (!element) return;
        element.srcObject = state.preview;
        return () => { element.srcObject = null; };
    }, [state.preview]);
    return <section className="mt-5 space-y-3" aria-label="Interview recording">
        <h3 className="font-bold">Interview recording</h3>
        <p className="text-xs leading-5 text-slate-600">Your microphone and camera are recorded throughout the interview for authorized support and development troubleshooting. Recordings are uploaded to private storage after the interview ends. Leaving or refreshing before verification may lose unuploaded recordings.</p>
        {state.preview && <video ref={video} autoPlay playsInline muted className="aspect-video w-full rounded-lg bg-slate-900 object-contain" aria-label="Live local camera preview" />}
        <p role="status" className="text-sm">{state.phase === "idle" ? "Recording not started" : state.phase === "acquiring" ? "Waiting for device permissions…" : state.phase === "recording" ? "● Recording audio and video" : state.phase === "stopping" ? "Finalizing audio and video…" : state.phase === "ready" ? "Recordings finalized in memory" : state.phase === "uploaded" ? "Both recordings verified by the server" : "Recording unavailable"}</p>
        {state.error && <p role="alert" className="text-sm text-red-800">{state.error}</p>}
        {state.phase === "idle" && <button type="button" disabled={!canStart} className={control} onClick={onStart}>Agree and start recording</button>}
        {state.phase === "acquiring" && <button type="button" className={control} onClick={onCancel}>Cancel device request</button>}
        {state.phase === "recording" && <button type="button" disabled={!canStop} className={control} onClick={onStop}>Stop and discard recording</button>}
        {(state.phase === "recording" || state.phase === "stopping" || state.phase === "ready") && <p className="text-xs text-slate-500">Audio {(state.audioBytes / 1048576).toFixed(1)} MiB · Video {(state.videoBytes / 1048576).toFixed(1)} MiB</p>}
        {(state.phase === "failed" || state.phase === "ready") && <p className="text-xs">Recording cannot be restarted in this interview.</p>}
    </section>;
}
