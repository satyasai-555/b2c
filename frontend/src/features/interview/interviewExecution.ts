import { isObjectId, isUuid } from "../../lib/identifiers";
import { verifiedSession } from "./readySession";
import type { InterviewAnswerRequest, InterviewProgressResponse, InterviewQuestionResponse, InterviewSessionResponse, InterviewStatus } from "./types/interviewSession";

export const MAX_ANSWER_LENGTH = 20_000;
const categories = ["TECHNICAL_SKILL", "SOFT_SKILL", "BEHAVIORAL_COMPETENCY"];
const nonBlank = (v: unknown): v is string => typeof v === "string" && v.trim().length > 0;
const count = (v: unknown): v is number => typeof v === "number" && Number.isSafeInteger(v) && v >= 0;
export const isActive = (status: InterviewStatus) => status === "STARTED" || status === "IN_PROGRESS";
export const canTerminate = (status: InterviewStatus) => isActive(status) || status === "CONFIGURED" || status === "START_FAILED";
const sameId = (a: unknown, b: unknown) => isObjectId(a) && isObjectId(b) && a === b;
const sameToken = (a: unknown, b: unknown) => isUuid(a) && isUuid(b) && a.toLowerCase() === b.toLowerCase();

export function verifiedProgress(value: InterviewProgressResponse, session: InterviewSessionResponse): InterviewProgressResponse {
    if (!value || !sameId(value.interviewSessionId, session.interviewSessionId)
        || !isActive(value.status) || !count(value.totalQuestions) || value.totalQuestions === 0
        || value.totalQuestions !== session.totalQuestions || !count(value.answeredQuestions)
        || value.answeredQuestions > value.totalQuestions || typeof value.allQuestionsAnswered !== "boolean"
        || typeof value.nextQuestionDecisionPending !== "boolean") throw new Error("Invalid interview progress.");
    const q = value.currentQuestion;
    if (value.allQuestionsAnswered) {
        if (value.status !== "IN_PROGRESS" || value.answeredQuestions !== value.totalQuestions || q !== null || value.nextQuestionDecisionPending)
            throw new Error("Invalid terminal interview progress.");
    } else if (q === null) {
        if (!value.nextQuestionDecisionPending) throw new Error("Current question is missing.");
    } else if (!q || !isObjectId(q.questionId) || !isUuid(q.answerToken) || !count(q.sequenceNumber)
        || q.sequenceNumber < 1 || q.sequenceNumber > value.totalQuestions || !categories.includes(q.category)
        || !nonBlank(q.question) || typeof q.followUp !== "boolean" || !Array.isArray(q.skills)
        || !q.skills.every(nonBlank)) throw new Error("Invalid current question.");
    return value;
}

export function buildAnswer(
    progress: InterviewProgressResponse | null,
    text: string
): InterviewAnswerRequest | null {

    const q = progress?.currentQuestion;

    if (!progress
        || !q
        || !isActive(progress.status)
        || progress.allQuestionsAnswered
        || progress.nextQuestionDecisionPending
        || !isObjectId(q.questionId)
        || !isUuid(q.answerToken)
        || typeof text !== "string"
        || text.length > MAX_ANSWER_LENGTH) {

        return null;
    }

    return {
        questionId: q.questionId,
        answerToken: q.answerToken,
        answerText: text.trim()
    };
}

export function sameQuestion(a: InterviewQuestionResponse | null, b: InterviewQuestionResponse | null): boolean {
    return !!a && !!b && sameId(a.questionId, b.questionId) && sameToken(a.answerToken, b.answerToken)
        && a.followUp === b.followUp && a.question === b.question && a.sequenceNumber === b.sequenceNumber;
}

/** A changed token or authoritative terminal flag establishes progression, not a local counter. */
export function submissionResolved(progress: InterviewProgressResponse, sent: InterviewAnswerRequest): boolean {
    return !progress.nextQuestionDecisionPending && (progress.allQuestionsAnswered
        || (!!progress.currentQuestion && !sameToken(progress.currentQuestion.answerToken, sent.answerToken)));
}

export function verifiedSubmission(value: InterviewProgressResponse, session: InterviewSessionResponse, previous: InterviewProgressResponse, sent: InterviewAnswerRequest): InterviewProgressResponse {
    const progress = verifiedProgress(value, session);
    if (progress.status !== "IN_PROGRESS" || progress.answeredQuestions < previous.answeredQuestions
        || (!progress.nextQuestionDecisionPending && !submissionResolved(progress, sent)))
        throw new Error("The answer outcome could not be verified.");
    return progress;
}

export function elapsedLabel(startedAt: string | null, now: number): string {
    const start = startedAt ? Date.parse(startedAt) : NaN;
    if (!Number.isFinite(start) || !Number.isFinite(now)) return "Unavailable";
    const seconds = Math.max(0, Math.floor((now - start) / 1000));
    return `${String(Math.floor(seconds / 60)).padStart(2, "0")}:${String(seconds % 60).padStart(2, "0")}`;
}

type ExecutionApi = {
    getSession: (id: string, signal?: AbortSignal) => Promise<InterviewSessionResponse>;
    getCurrentQuestion: (id: string, signal?: AbortSignal) => Promise<InterviewProgressResponse>;
    submitAnswer: (id: string, answer: InterviewAnswerRequest, signal?: AbortSignal) => Promise<InterviewProgressResponse>;
    terminateSession: (id: string, signal?: AbortSignal) => Promise<InterviewSessionResponse>;
};
export type ExecutionSnapshot = { session: InterviewSessionResponse; progress: InterviewProgressResponse | null };

/** GET only: terminal sessions do not call the active-question API. */
export async function loadExecution(api: ExecutionApi, id: string, signal?: AbortSignal): Promise<ExecutionSnapshot> {
    const session = verifiedSession(await api.getSession(id, signal), id);
    signal?.throwIfAborted();
    const progress = isActive(session.status) ? verifiedProgress(await api.getCurrentQuestion(id, signal), session) : null;
    signal?.throwIfAborted();
    return { session, progress };
}

export async function sendAnswer(api: ExecutionApi, snapshot: ExecutionSnapshot, text: string, signal?: AbortSignal) {
    const progress = snapshot.progress;
    const sent = buildAnswer(progress, text);
    if (!progress || !sent) throw new Error("No valid answer can be submitted.");
    signal?.throwIfAborted();
    const result = await api.submitAnswer(snapshot.session.interviewSessionId, sent, signal);
    signal?.throwIfAborted();
    return verifiedSubmission(result, snapshot.session, progress, sent);
}

export async function endExecution(api: ExecutionApi, snapshot: ExecutionSnapshot, signal?: AbortSignal): Promise<ExecutionSnapshot> {
    const status = snapshot.progress?.status ?? snapshot.session.status;
    if (!canTerminate(status)) throw new Error("Interview cannot be terminated.");
    signal?.throwIfAborted();
    const session = verifiedSession(await api.terminateSession(snapshot.session.interviewSessionId, signal), snapshot.session.interviewSessionId);
    signal?.throwIfAborted();
    if (session.status !== "TERMINATED") throw new Error("Termination could not be verified.");
    return { session, progress: null };
}
