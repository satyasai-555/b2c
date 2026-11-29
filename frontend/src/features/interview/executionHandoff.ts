import { verifiedStart } from "./readySession";
import type { InterviewStartResponse } from "./types/interviewSession";

export type ExecutionHandoff = {
    start: InterviewStartResponse;
    microphoneDeviceId: string | null;
    cameraDeviceId: string | null;
};
// In-memory only. A full page reload must not silently resume an active interview.
let handoff: { subject: string; value: ExecutionHandoff } | null = null;
export function prepareExecutionHandoff(subject: string, id: string, start: InterviewStartResponse, microphoneDeviceId: string | null, cameraDeviceId: string | null) {
    handoff = null;
    handoff = subject ? { subject, value: { start: verifiedStart(start, id), microphoneDeviceId, cameraDeviceId } } : null;
}
export function readExecutionHandoff(subject: string, id: string): ExecutionHandoff | null {
    return handoff?.subject === subject && handoff.value.start.session.interviewSessionId.toLowerCase() === id.toLowerCase() ? handoff.value : null;
}
export function clearExecutionHandoff(value: ExecutionHandoff | null) {
    if (handoff?.value === value) handoff = null;
}
