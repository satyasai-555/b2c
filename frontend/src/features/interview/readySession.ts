import { isObjectId, isUuid } from "../../lib/identifiers";
import type { InterviewSessionResponse, InterviewStartResponse, InterviewStatus } from "./types/interviewSession";

const statuses: readonly InterviewStatus[] = ["CONFIGURED", "STARTING", "STARTED", "START_FAILED", "IN_PROGRESS", "COMPLETED", "TERMINATED"];
const evaluationStatuses = ["NOT_STARTED", "PROCESSING", "COMPLETED", "FAILED"];
const categories = ["TECHNICAL_SKILL", "SOFT_SKILL", "BEHAVIORAL_COMPETENCY"];
const validCount = (v: unknown): v is number => typeof v === "number" && Number.isSafeInteger(v) && v > 0;
const nonBlank = (v: unknown): v is string => typeof v === "string" && v.trim().length > 0;
const sameId = (a: unknown, b: string) => isObjectId(a) && isObjectId(b) && a === b;

export function readSessionId(search: string): string | null {
    const ids = new URLSearchParams(search).getAll("interviewSessionId");
    return ids.length === 1 && isObjectId(ids[0]) ? ids[0] : null;
}

export function verifiedSession(response: InterviewSessionResponse | null | undefined, id: string): InterviewSessionResponse {
    if (!response || !sameId(response.interviewSessionId, id) || !isObjectId(response.cvId)
        || !statuses.includes(response.status) || !evaluationStatuses.includes(response.interviewEvaluationStatus)
        || !Array.isArray(response.selectedSkills) || !response.selectedSkills.length
        || !response.selectedSkills.every(nonBlank)
        || (response.totalQuestions !== null && !validCount(response.totalQuestions))
        || (response.interviewType !== "ROLE_BASED" && response.interviewType !== "JD_BASED")
        || (response.interviewType === "ROLE_BASED" && (!nonBlank(response.targetRole) || response.jdId !== null))
        || (response.interviewType === "JD_BASED" && !isObjectId(response.jdId))) {
        throw new Error("The interview session response could not be verified.");
    }
    return response;
}

export function startAction(status: InterviewStatus): "Start Interview" | "Recover Start" | null {
    switch (status) {
        case "CONFIGURED": return "Start Interview";
        case "STARTING": case "STARTED": return "Recover Start";
        default: return null;
    }
}

export function canStart(status: InterviewStatus | undefined, microphoneReady: boolean, cameraReady: boolean, busy: boolean, needsStatusCheck: boolean): boolean {
    return status !== undefined && startAction(status) !== null && microphoneReady && cameraReady && !busy && !needsStatusCheck;
}

export function verifiedStart(response: InterviewStartResponse, id: string): InterviewStartResponse {
    const session = verifiedSession(response?.session, id);
    const q = response.firstQuestion;
    if (session.status !== "STARTED" || !validCount(session.totalQuestions) || !nonBlank(session.startedAt)
        || !q || !isObjectId(q.questionId) || !isUuid(q.answerToken) || q.followUp !== false
        || !validCount(q.sequenceNumber) || q.sequenceNumber > session.totalQuestions
        || !categories.includes(q.category) || !nonBlank(q.question)
        || !Array.isArray(q.skills) || !q.skills.every(nonBlank)) {
        throw new Error("The started interview response could not be verified. Check its status before retrying.");
    }
    return response;
}

export function sessionUrl(id: string): string {
    if (!isObjectId(id)) throw new Error("Invalid interview session ID.");
    return `/interview/session?interviewSessionId=${encodeURIComponent(id)}`;
}

export function questionCountLabel(count: number | null): string {
    return validCount(count) ? `${count} main ${count === 1 ? "question" : "questions"}` : "Generated at start";
}
