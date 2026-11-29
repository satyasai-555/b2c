import type { SpeechTokenResponse } from "../types/interviewRecording";

export const SPEECH_LOCALE = "en-IN";
export const MAX_ANSWER_CHARS = 20_000;
export const TOKEN_SAFETY_MS = 15_000;

export function verifySpeechToken(value: SpeechTokenResponse, now = Date.now()): SpeechTokenResponse {
    if (!value || typeof value.token !== "string" || !value.token.trim()
        || typeof value.region !== "string" || !/^[a-z][a-z0-9]{1,39}$/.test(value.region)
        || typeof value.expiresAt !== "string" || typeof value.refreshAfter !== "string") {
        throw new Error("Invalid speech credentials.");
    }
    const expires = Date.parse(value.expiresAt);
    const refresh = Date.parse(value.refreshAfter);
    if (!Number.isFinite(expires) || !Number.isFinite(refresh) || expires <= now + TOKEN_SAFETY_MS
        || refresh <= now || refresh >= expires) throw new Error("Invalid speech credential lifetime.");
    return value;
}

export function renewalDelay(token: SpeechTokenResponse, now = Date.now()): number {
    return Math.max(0, Math.min(Date.parse(token.refreshAfter), Date.parse(token.expiresAt) - TOKEN_SAFETY_MS) - now);
}

export function mergeFinalTranscript(previous: string, segment: string): string | null {
    const clean = segment.trim();
    if (!clean) return previous;
    const next = previous.trimEnd() + (previous.trimEnd() ? " " : "") + clean;
    return next.length <= MAX_ANSWER_CHARS ? next : null;
}

export function withDeadline<T>(promise: Promise<T>, signal: AbortSignal, timeoutMs: number): Promise<T> {
    return new Promise((resolve, reject) => {
        if (signal.aborted) { void promise.catch(() => {}); reject(new Error("Speech operation cancelled.")); return; }
        const finish = () => { clearTimeout(timer); signal.removeEventListener("abort", abort); };
        const abort = () => { finish(); reject(new Error("Speech operation cancelled.")); };
        const timer = setTimeout(() => { finish(); reject(new Error("Speech operation timed out.")); }, timeoutMs);
        signal.addEventListener("abort", abort, { once: true });
        promise.then(v => { finish(); resolve(v); }, e => { finish(); reject(e); });
    });
}

/** A single owner of speech resources; stale callbacks cannot act on another operation. */
export class SpeechOperationGate {
    private current: AbortController | null = null;
    begin(): AbortController | null {
        if (this.current) return null;
        this.current = new AbortController();
        return this.current;
    }
    owns(operation: AbortController): boolean { return this.current === operation && !operation.signal.aborted; }
    finish(operation: AbortController): boolean {
        if (this.current !== operation) return false;
        this.current = null;
        operation.abort();
        return true;
    }
    cancel(): void { if (this.current) this.finish(this.current); }
}
