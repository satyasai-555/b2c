import { useEffect, useRef } from "react";
import type { CaptureState } from "./interviewCapture";

type Props = { state: CaptureState; canStop: boolean; onStop: () => void; onCancel: () => void; onPause: () => void; onResume: () => void; compact?: boolean };
const control = "rounded-lg border border-indigo-200 px-3 py-2 text-sm font-semibold disabled:opacity-40";
export default function RecordingPanel({ state, canStop, onStop, onCancel, onPause, onResume, compact = false }: Props) {
    const video = useRef<HTMLVideoElement>(null);
    useEffect(() => {
        const element = video.current;
        if (!element) return;
        element.srcObject = state.preview;
        return () => { element.srcObject = null; };
    }, [state.preview]);
    return <section className={`${compact ? "absolute right-4 top-4 z-10 w-64" : "mt-5 space-y-3"} space-y-3`} aria-label="Interview recording">
        {!compact && <><h3 className="font-bold">Interview recording</h3>
        <p className="text-xs leading-5 text-slate-600">Your microphone and camera are recorded throughout the interview for authorized support and development troubleshooting. Recordings are uploaded to private storage after the interview ends. Leaving or refreshing before verification may lose unuploaded recordings.</p></>}
        {state.preview && <video ref={video} autoPlay playsInline muted className={`${compact ? "ml-auto h-28 w-48" : "aspect-video w-full"} rounded-lg bg-slate-900 object-cover`} aria-label="Live local camera preview" />}
        {!compact && <p role="status" className="text-sm">{state.phase === "idle" ? "Recording not started" : state.phase === "acquiring" ? "Waiting for device permissions…" : state.phase === "recording" ? "● Recording audio and video" : state.phase === "paused" ? "Recording paused" : state.phase === "stopping" ? "Finalizing audio and video…" : state.phase === "ready" ? "Recordings finalized in memory" : state.phase === "uploaded" ? "Both recordings verified by the server" : "Recording unavailable"}</p>}
        {state.error && <p role="alert" className="text-sm text-red-800">{state.error}</p>}
        {state.phase === "idle" && <p className="text-sm text-slate-600">Recording will start automatically when the interview opens.</p>}
        {state.phase === "acquiring" && <button type="button" className={control} onClick={onCancel}>Cancel device request</button>}
        {!compact && <div className="flex flex-wrap items-center gap-2">
            {state.phase === "recording" && <button type="button" className={control} onClick={onPause}>Pause</button>}
            {state.phase === "paused" && <button type="button" className={control} onClick={onResume}>Resume</button>}
            {state.phase === "recording" && <button type="button" disabled={!canStop} className={control} onClick={onStop}>Stop recording</button>}
        </div>}
        {!compact && (state.phase === "recording" || state.phase === "stopping" || state.phase === "ready") && <p className="text-xs text-slate-500">Audio {(state.audioBytes / 1048576).toFixed(1)} MiB · Video {(state.videoBytes / 1048576).toFixed(1)} MiB</p>}
        {(state.phase === "failed" || state.phase === "ready") && <p className="text-xs">Recording cannot be restarted in this interview.</p>}
    </section>;
}
