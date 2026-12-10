import type { RecordingContentType, RecordingType } from "../types/interviewRecording";

export const MAX_AUDIO_BYTES = 50 * 1024 * 1024;
export const MAX_VIDEO_BYTES = 500 * 1024 * 1024;
export const CHUNK_INTERVAL_MS = 1000;
export type CapturePhase = "idle" | "acquiring" | "recording" | "paused" | "stopping" | "ready" | "uploaded" | "failed";
export type CapturedRecording = { type: RecordingType; contentType: RecordingContentType; blob: Blob };
export type CaptureEnd = "answered" | "terminated";
export type CaptureResult = { reason: CaptureEnd; audio: CapturedRecording; video: CapturedRecording; startedAt: number; stoppedAt: number };
export type CaptureState = { phase: CapturePhase; error: string; audioBytes: number; videoBytes: number; preview: MediaStream | null };
const formats: Record<RecordingType, readonly string[]> = {
    AUDIO: ["audio/webm;codecs=opus", "audio/webm", "audio/mp4", "audio/ogg;codecs=opus", "audio/ogg"],
    VIDEO: ["video/webm;codecs=vp8,opus", "video/webm", "video/mp4"],
};
export function recordingContentType(type: RecordingType, mime: string): RecordingContentType | null {
    const base = mime.split(";")[0].trim().toLowerCase();
    const accepted = type === "AUDIO" ? ["audio/webm", "audio/mp4", "audio/ogg"] : ["video/webm", "video/mp4"];
    return accepted.includes(base) ? base as RecordingContentType : null;
}
export function selectFormat(type: RecordingType, supports: (mime: string) => boolean): string {
    const mime = formats[type].find(supports);
    if (!mime) throw new Error("Unsupported recording format.");
    return mime;
}
export function deviceConstraints(microphone: string | null, camera: string | null): MediaStreamConstraints {
    return {
        audio: { ...(microphone ? { deviceId: { exact: microphone } } : {}), echoCancellation: true, noiseSuppression: true },
        video: { ...(camera ? { deviceId: { exact: camera } } : {}), width: { ideal: 640 }, height: { ideal: 480 }, frameRate: { ideal: 24, max: 30 } },
    };
}
function release(stream: MediaStream | null) { stream?.getTracks().forEach(track => track.stop()); }
export type CaptureEnvironment = {
    acquire: (constraints: MediaStreamConstraints) => Promise<MediaStream>;
    supports: (mime: string) => boolean;
    stream: (tracks: MediaStreamTrack[]) => MediaStream;
    recorder: (stream: MediaStream, options: MediaRecorderOptions) => MediaRecorder;
    now: () => number;
};
const browser: CaptureEnvironment = {
    acquire: constraints => navigator.mediaDevices.getUserMedia(constraints),
    supports: mime => typeof MediaRecorder !== "undefined" && MediaRecorder.isTypeSupported(mime),
    stream: tracks => new MediaStream(tracks),
    recorder: (stream, options) => new MediaRecorder(stream, options),
    now: () => Date.now(),
};
type Part = { type: RecordingType; recorder: MediaRecorder; contentType: RecordingContentType; chunks: Blob[]; bytes: number; stopped: boolean };
const initial = (): CaptureState => ({ phase: "idle", error: "", audioBytes: 0, videoBytes: 0, preview: null });

/** Owns one recording attempt. No retry or segment concatenation after capture begins. */
export class InterviewCapture {
    private current = initial();
    private source: MediaStream | null = null;
    private parts: Part[] = [];
    private clones = new Set<MediaStreamTrack>();
    private result: CaptureResult | null = null;
    private generation = 0;
    private timer: ReturnType<typeof setTimeout> | undefined;
    private startedAt = 0;
    private endReason: CaptureEnd | null = null;
    private ended = () => this.fail("A recording device disconnected. The incomplete recording was discarded.");
    constructor(private readonly notify: (state: CaptureState) => void, private readonly env: CaptureEnvironment = browser) {}
    get state(): CaptureState { return this.current; }
    get completed(): CaptureResult | null { return this.result; }
    private publish(state: Partial<CaptureState>) { this.current = { ...this.current, ...state }; this.notify(this.current); }
    async start(microphone: string | null, camera: string | null): Promise<void> {
        if (this.current.phase !== "idle") return;
        const generation = ++this.generation;
        this.publish({ phase: "acquiring", error: "" });
        try {
            const audioFormat = selectFormat("AUDIO", this.env.supports);
            const videoFormat = selectFormat("VIDEO", this.env.supports);
            this.timer = setTimeout(() => { if (this.generation === generation) this.fail("Device permission request timed out."); }, 30_000);
            const stream = await this.env.acquire(deviceConstraints(microphone, camera));
            if (generation !== this.generation) { release(stream); return; }
            clearTimeout(this.timer);
            this.source = stream;
            const audio = stream.getAudioTracks(); const video = stream.getVideoTracks();
            if (audio.length !== 1 || video.length !== 1 || [...audio, ...video].some(t => t.readyState !== "live")) throw new Error("Devices unavailable.");
            stream.getTracks().forEach(track => track.addEventListener("ended", this.ended));
            this.parts.push(this.createPart("AUDIO", this.env.stream(audio), audioFormat));
            // Video includes microphone sound for authorized support playback.
            this.parts.push(this.createPart("VIDEO", this.env.stream([...video, ...audio]), videoFormat));
            this.startedAt = this.env.now();
            for (const part of this.parts) part.recorder.start(CHUNK_INTERVAL_MS);
            if (generation !== this.generation) return;
            this.publish({ phase: "recording", preview: stream });
        } catch {
            if (generation === this.generation) this.fail("Unable to start audio and video recording. Check devices and browser support.");
        }
    }
    private createPart(type: RecordingType, stream: MediaStream, mime: string): Part {
        const recorder = this.env.recorder(stream, { mimeType: mime, audioBitsPerSecond: 64_000, ...(type === "VIDEO" ? { videoBitsPerSecond: 1_000_000 } : {}) });
        const contentType = recordingContentType(type, recorder.mimeType);
        if (!contentType) throw new Error("Invalid recording format.");
        const part: Part = { type, recorder, contentType, chunks: [], bytes: 0, stopped: false };
        recorder.ondataavailable = event => {
            if (!this.parts.includes(part) || part.stopped || !event.data.size) return;
            const actual = event.data.type ? recordingContentType(type, event.data.type) : contentType;
            if (actual !== contentType) { this.fail("The recording format changed unexpectedly."); return; }
            const bytes = part.bytes + event.data.size;
            if (bytes > (type === "AUDIO" ? MAX_AUDIO_BYTES : MAX_VIDEO_BYTES)) { this.fail("Recording size limit reached. The incomplete recording was discarded."); return; }
            part.bytes = bytes; part.chunks.push(event.data);
            this.publish(type === "AUDIO" ? { audioBytes: bytes } : { videoBytes: bytes });
        };
        recorder.onerror = () => this.fail("A media recording error occurred. The incomplete recording was discarded.");
        recorder.onstop = () => {
            if (!this.parts.includes(part)) return;
            if (this.current.phase !== "stopping") { this.fail("Recording stopped unexpectedly."); return; }
            part.stopped = true;
            if (this.parts.every(p => p.stopped)) this.finalize();
        };
        return part;
    }
    /** The speech SDK gets an independently owned clone, never the recorder's original track. */
    cloneMicrophone(): MediaStream {
        const track = this.source?.getAudioTracks()[0];
        if (this.current.phase !== "recording" || !track || track.readyState !== "live") throw new Error("Recording microphone unavailable.");
        for (const previous of this.clones) if (previous.readyState === "ended") this.clones.delete(previous);
        const clone = track.clone();
        try {
            const stream = this.env.stream([clone]);
            this.clones.add(clone);
            return stream;
        } catch (cause) { clone.stop(); throw cause; }
    }
    cancelAcquisition(): void {
        if (this.current.phase !== "acquiring") return;
        this.cleanup(); this.publish(initial());
    }
    interrupt(): void {
        if (this.current.phase === "acquiring") { this.cancelAcquisition(); return; }
        if (this.current.phase === "recording" || this.current.phase === "paused" || this.current.phase === "stopping") this.fail("Recording interrupted. The incomplete recording was discarded.");
    }
    stop(reason: CaptureEnd): void {
        if (this.current.phase === "acquiring") { this.cancelAcquisition(); return; }
        if (this.current.phase !== "recording" && this.current.phase !== "paused") return;
        this.endReason = reason;
        this.publish({ phase: "stopping" });
        this.timer = setTimeout(() => this.fail("Recording finalization timed out."), 15_000);
        try {
            for (const part of [...this.parts]) {
                if (part.recorder.state !== "recording" && part.recorder.state !== "paused") throw new Error("Recorder not active.");
                part.recorder.stop();
            }
        } catch { this.fail("Unable to finalize recordings."); }
    }
    pause(): void {
        if (this.current.phase !== "recording") return;
        for (const part of this.parts) if (part.recorder.state === "recording") part.recorder.pause();
        this.publish({ phase: "paused" });
    }
    resume(): void {
        if (this.current.phase !== "paused") return;
        for (const part of this.parts) if (part.recorder.state === "paused") part.recorder.resume();
        this.publish({ phase: "recording" });
    }
    private finalize() {
        try {
            const make = (type: RecordingType): CapturedRecording => {
                const part = this.parts.find(p => p.type === type);
                if (!part?.bytes) throw new Error("Empty recording.");
                const blob = new Blob(part.chunks, { type: part.contentType });
                if (blob.size !== part.bytes) throw new Error("Invalid recording size.");
                return { type, contentType: part.contentType, blob };
            };
            if (!this.endReason) throw new Error("Missing recording end reason.");
            this.result = { reason: this.endReason, audio: make("AUDIO"), video: make("VIDEO"), startedAt: this.startedAt, stoppedAt: this.env.now() };
            this.cleanup(); this.publish({ phase: "ready", preview: null });
        } catch { this.fail("One or both recordings are empty or invalid."); }
    }
    private fail(error: string) {
        this.result = null; this.cleanup(); this.publish({ ...initial(), phase: "failed", error });
    }
    private cleanup() {
        ++this.generation; clearTimeout(this.timer);
        const parts = this.parts; this.parts = [];
        for (const part of parts) {
            part.recorder.ondataavailable = null; part.recorder.onerror = null; part.recorder.onstop = null;
            try { if (part.recorder.state !== "inactive") part.recorder.stop(); } catch { /* best effort */ }
            part.chunks = [];
        }
        for (const clone of this.clones) clone.stop();
        this.clones.clear();
        this.source?.getTracks().forEach(track => track.removeEventListener("ended", this.ended));
        release(this.source); this.source = null;
    }
    releaseUploaded(): void {
        if (this.current.phase !== "ready") return;
        this.result = null; this.publish({ phase: "uploaded" });
    }
    dispose(): void { this.cleanup(); this.result = null; this.endReason = null; this.current = initial(); }
}
