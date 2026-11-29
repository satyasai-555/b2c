import type { RecordingType, RecordingUploadResponse, RecordingCompleteRequest } from "../types/interviewRecording";
import type { InterviewSessionResponse } from "../types/interviewSession";
import type { CaptureResult, CapturedRecording } from "./interviewCapture";
import { MAX_AUDIO_BYTES, MAX_VIDEO_BYTES, recordingContentType } from "./interviewCapture";
import { verifiedSession } from "../readySession";
import type { createInterviewApi } from "../../../services/interviewApi";

export const BLOCK_BYTES = 4 * 1024 * 1024;
const VERSION = "2023-11-03";
const types = ["AUDIO", "VIDEO"] as const;
export type UploadPhase = "pending" | "staging" | "committing" | "commit-unknown" | "verify-pending" | "verifying" | "verified";
export type UploadPart = { phase: UploadPhase; stagedBytes: number; totalBytes: number; message: string };
export type UploadState = { busy: boolean; error: string; audio: UploadPart; video: UploadPart };
const empty = (): UploadPart => ({ phase: "pending", stagedBytes: 0, totalBytes: 0, message: "" });
export const initialUpload = (): UploadState => ({ busy: false, error: "", audio: empty(), video: empty() });
export type UploadApi = Pick<ReturnType<typeof createInterviewApi>, "getSession" | "createRecordingUpload" | "completeRecordingUpload">;
type Environment = { fetch: typeof fetch; now: () => number; nonce: () => string };
const browser: Environment = { fetch: (...args) => fetch(...args), now: () => Date.now(), nonce: () => crypto.randomUUID() };
const key = (type: RecordingType) => type === "AUDIO" ? "audio" : "video";
export function terminalSession(session: InterviewSessionResponse, id: string) {
    const s = verifiedSession(session, id);
    if (!s.startedAt || !["COMPLETED", "TERMINATED"].includes(s.status)) throw new Error("Interview must be completed or terminated before upload.");
    return s;
}
export function validateRecording(recording: CapturedRecording, type: RecordingType) {
    if (recording.type !== type || !(recording.blob instanceof Blob) || !recording.blob.size || recording.blob.size > (type === "AUDIO" ? MAX_AUDIO_BYTES : MAX_VIDEO_BYTES)
        || recordingContentType(type, recording.contentType) !== recording.contentType || recording.blob.type !== recording.contentType) throw new Error("Invalid recording.");
}
export function validateTarget(target: RecordingUploadResponse, recording: CapturedRecording, now: number): string {
    const u = new URL(target.uploadUrl);
    const expiry = Date.parse(target.expiresAt);
    const sasExpiry = Date.parse(u.searchParams.get("se") ?? "");
    const sp = u.searchParams.get("sp") ?? "";
    // Azure public-cloud Blob endpoint only; never send media to an arbitrary URL.
    if (target.recordingType !== recording.type || target.contentType !== recording.contentType || u.protocol !== "https:" || u.port || u.username || u.password || u.hash
        || !/^[a-z0-9]{3,24}\.blob\.core\.windows\.net$/.test(u.hostname) || u.pathname.split("/").filter(Boolean).length < 2
        || !u.searchParams.get("sig") || u.searchParams.get("sr") !== "b" || u.searchParams.get("spr") !== "https"
        || !sp.includes("w") || !/^[cw]+$/.test(sp) || u.searchParams.has("comp") || u.searchParams.has("blockid") || u.searchParams.has("snapshot") || u.searchParams.has("versionid")
        || !Number.isFinite(expiry) || !Number.isFinite(sasExpiry) || Math.min(expiry, sasExpiry) <= now + 5000) throw new Error("Invalid or expired upload authorization.");
    return target.uploadUrl;
}
export function blockId(nonce: string, index: number): string {
    if (!/^[a-f0-9-]{36}$/i.test(nonce) || !Number.isInteger(index) || index < 0 || index >= 10000) throw new Error("Invalid block identifier.");
    return btoa(`${nonce}:${String(index).padStart(4, "0")}`);
}
export function blockList(ids: readonly string[]): string {
    if (!ids.length || ids.some(id => !/^[A-Za-z0-9+/]+={0,2}$/.test(id))) throw new Error("Invalid block list.");
    return `<?xml version="1.0" encoding="utf-8"?><BlockList>${ids.map(id => `<Uncommitted>${id}</Uncommitted>`).join("")}</BlockList>`;
}
export function committedEtag(value: string | null): string {
    if (!value || !/^"[A-Za-z0-9]{1,198}"$/.test(value)) throw new Error("Missing or invalid recording ETag.");
    return value;
}
async function put(env: Environment, url: string, body: Blob | string, headers: Record<string,string>, signal: AbortSignal): Promise<Response> {
    signal.throwIfAborted();
    const controller = new AbortController();
    const abort = () => controller.abort();
    signal.addEventListener("abort", abort, { once: true });
    const timer = setTimeout(abort, 90_000);
    try {
        const response = await env.fetch(url, { method: "PUT", body, headers: { "x-ms-version": VERSION, ...headers }, credentials: "omit", redirect: "error", cache: "no-store", referrerPolicy: "no-referrer", signal: controller.signal });
        controller.signal.throwIfAborted();
        if (response.status !== 201) throw new Error("Recording storage rejected the request.");
        return response;
    } finally { clearTimeout(timer); signal.removeEventListener("abort", abort); }
}
export const uploadsVerified = (state: UploadState) => state.audio.phase === "verified" && state.video.phase === "verified";
export const canUpload = (state: UploadState) => !state.busy && [state.audio, state.video].some(p => p.phase === "pending" || p.phase === "verify-pending");

/** One capture, one terminal session. Never replay an uncertain commit or restage a verified part. */
export class RecordingUpload {
    private current = initialUpload();
    private receipts: Partial<Record<RecordingType, RecordingCompleteRequest>> = {};
    private controller: AbortController | null = null;
    private bound: { id: string; capture: CaptureResult } | null = null;
    private disposed = false;
    constructor(private notify: (state: UploadState) => void, private env: Environment = browser) {}
    get state() { return this.current; }
    private publish(patch: Partial<UploadState>) { this.current = { ...this.current, ...patch }; if (!this.disposed) this.notify(this.current); }
    private part(type: RecordingType, patch: Partial<UploadPart>) { const k = key(type); this.publish({ [k]: { ...this.current[k], ...patch } }); }
    async run(api: UploadApi, id: string, capture: CaptureResult): Promise<void> {
        if (this.disposed || this.controller || !canUpload(this.current)) return;
        if (this.bound && (this.bound.id !== id || this.bound.capture !== capture)) { this.publish({ error: "Recording identity changed. Contact support." }); return; }
        try { validateRecording(capture.audio, "AUDIO"); validateRecording(capture.video, "VIDEO"); }
        catch { this.publish({ error: "The recordings are unavailable or invalid." }); return; }
        this.bound = { id, capture };
        const controller = new AbortController(); this.controller = controller;
        const signal = controller.signal;
        this.publish({ busy: true, error: "" });
        try {
            const session = terminalSession(await api.getSession(id, signal), id);
            signal.throwIfAborted();
            if (session.status === "COMPLETED" && capture.reason !== "answered") throw new Error("Recording reason mismatch.");
            for (const type of types) {
                if (signal.aborted) break;
                const phase = this.current[key(type)].phase;
                if (phase !== "pending" && phase !== "verify-pending") continue;
                const recording = capture[key(type)];
                if (phase === "pending") {
                    this.part(type, { phase: "staging", totalBytes: recording.blob.size, stagedBytes: 0, message: "" });
                    try {
                        const target = await api.createRecordingUpload(id, type, { contentType: recording.contentType }, signal);
                        signal.throwIfAborted();
                        const url = validateTarget(target, recording, this.env.now());
                        const ids: string[] = []; const nonce = this.env.nonce();
                        for (let offset = 0; offset < recording.blob.size; offset += BLOCK_BYTES) {
                            signal.throwIfAborted(); validateTarget(target, recording, this.env.now());
                            const block = blockId(nonce, ids.length); ids.push(block);
                            const chunk = recording.blob.slice(offset, offset + BLOCK_BYTES);
                            await put(this.env, `${url}&comp=block&blockid=${encodeURIComponent(block)}`, chunk, { "Content-Type": "application/octet-stream" }, signal);
                            this.part(type, { stagedBytes: offset + chunk.size });
                        }
                        signal.throwIfAborted(); validateTarget(target, recording, this.env.now());
                        const xml = blockList(ids);
                        this.part(type, { phase: "committing" });
                        // No overwriting any already committed base Blob. A lost response cannot be recovered with write-only SAS.
                        const response = await put(this.env, `${url}&comp=blocklist`, xml, { "Content-Type": "application/xml", "x-ms-blob-content-type": recording.contentType, "If-None-Match": "*" }, signal);
                        this.receipts[type] = { sizeBytes: recording.blob.size, etag: committedEtag(response.headers.get("ETag")) };
                        this.part(type, { phase: "verify-pending" });
                    } catch {
                        const committing = this.current[key(type)].phase === "committing";
                        this.part(type, committing ? { phase: "commit-unknown", message: "Commit not confirmed. Do not upload again; contact support." } : { phase: "pending", message: "Upload stopped before commit. You may explicitly retry." });
                        continue;
                    }
                }
                if (signal.aborted) break;
                const receipt = this.receipts[type];
                if (!receipt) continue;
                this.part(type, { phase: "verifying", message: "" });
                try {
                    const response = terminalSession(await api.completeRecordingUpload(id, type, receipt, signal), id);
                    signal.throwIfAborted();
                    if (response.status !== session.status) throw new Error("Terminal status changed.");
                    this.part(type, { phase: "verified", message: "Recording verified." });
                    delete this.receipts[type];
                } catch { this.part(type, { phase: "verify-pending", message: "Verification not confirmed. Retry verification only." }); }
            }
        } catch { this.publish({ error: "Unable to confirm the terminal interview status. Check status before retrying." }); }
        finally {
            if (this.controller === controller) this.controller = null;
            if (uploadsVerified(this.current)) this.bound = null;
            this.publish({ busy: false });
        }
    }
    activate() { this.disposed = false; }
    cancel() { this.controller?.abort(); }
    dispose() { this.disposed = true; this.cancel(); this.bound = null; this.receipts = {}; }
}
