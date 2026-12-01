import { verifiedProgress } from "./interviewExecution";
import type { ExecutionSnapshot } from "./interviewExecution";
import { verifiedSession } from "./readySession";
import { isObjectId } from "../../lib/identifiers";
import type { InterviewSessionResponse } from "./types/interviewSession";
import type { InterviewEvaluationResponse, InterviewEvaluationReport } from "./types/interviewEvaluation";
import type { CapturePhase } from "./recording/interviewCapture";

export function completionReady(snapshot: ExecutionSnapshot | null): boolean {
    if (!snapshot?.progress) return false;
    try {
        const session = verifiedSession(snapshot.session, snapshot.session.interviewSessionId);
        if (!["STARTED", "IN_PROGRESS"].includes(session.status)) return false;
        const p = verifiedProgress(snapshot.progress, session);
        return p.status === "IN_PROGRESS" && p.allQuestionsAnswered && !p.nextQuestionDecisionPending && p.currentQuestion === null;
    } catch { return false; }
}
export function captureSettled(phase: CapturePhase): boolean {
    return phase === "ready" || phase === "failed" || phase === "idle" || phase === "uploaded";
}
export function verifiedCompleted(session: InterviewSessionResponse, id: string): InterviewSessionResponse {
    const s = verifiedSession(session, id);
    if (s.status !== "COMPLETED" || !s.startedAt || !s.completedAt || !Number.isFinite(Date.parse(s.completedAt))) throw new Error("Interview completion not confirmed.");
    return s;
}
export async function completeInterview(api: { completeSession: (id: string, signal?: AbortSignal) => Promise<InterviewSessionResponse> }, snapshot: ExecutionSnapshot, signal?: AbortSignal): Promise<ExecutionSnapshot> {
    if (!completionReady(snapshot)) throw new Error("Interview answers are incomplete.");
    signal?.throwIfAborted();
    const result = await api.completeSession(snapshot.session.interviewSessionId, signal);
    signal?.throwIfAborted();
    return { session: verifiedCompleted(result, snapshot.session.interviewSessionId), progress: null };
}
const nonBlank = (v: unknown) => typeof v === "string" && v.trim().length > 0;
const score = (v: unknown) => typeof v === "number" && Number.isInteger(v) && v >= 0 && v <= 100;
const strings = (v: unknown) => Array.isArray(v) && v.every(nonBlank);
const optionalText = (v: unknown) => v == null || typeof v === "string";
const optionalStrings = (v: unknown) => v == null || strings(v);
export function validateReport(r: InterviewEvaluationReport, total: number | null): void {
    if (!r || !nonBlank(r.evaluatedAt) || !Number.isFinite(Date.parse(r.evaluatedAt))
        || !score(r.interviewPerformance?.overallScore) || !nonBlank(r.interviewPerformance?.performanceLevel)
        || !nonBlank(r.summary?.verdict) || !score(r.performanceAtAGlance?.overallInterview?.score)
        || !score(r.performanceAtAGlance?.domainKnowledge?.score)) throw new Error("Invalid evaluation report.");
    for (const section of [r.hardSkills, r.softSkills, r.behavioralSkills]) {
        if (!score(section?.totalScore) || !Array.isArray(section.skills) || !section.skills.every(s => s && nonBlank(s.skill) && score(s.score) && nonBlank(s.level))) throw new Error("Invalid skills analysis.");
    }
    for (const feedback of [r.whatsWorking, r.whatToImprove]) {
        if (!Array.isArray(feedback) || !feedback.every(f => f && nonBlank(f.title) && nonBlank(f.description))) throw new Error("Invalid evaluation feedback.");
    }
    const review = r.questionByQuestionReview;
    if (!review || !Array.isArray(review.questions) || !review.questions.length || review.totalQuestionsAnalyzed !== review.questions.length || review.questions.length !== total) throw new Error("Invalid question review coverage.");
    const ids = new Set<string>();
    for (const q of review.questions) {
        if (!q || !isObjectId(q.questionId) || ids.has(q.questionId) || !["TECHNICAL_SKILL", "SOFT_SKILL", "BEHAVIORAL_COMPETENCY"].includes(q.category)
            || !strings(q.skills) || !nonBlank(q.question) || typeof q.answerText !== "string" || !score(q.score)
            || !optionalText(q.benchmarkIdealAnswer) || !optionalText(q.commonMistake) || !optionalStrings(q.keyCriterionChecklistMapped) || !optionalStrings(q.conceptsMissed)) throw new Error("Invalid question review.");
        ids.add(q.questionId);
    }
}
export function verifiedEvaluation(value: InterviewEvaluationResponse, id: string): InterviewEvaluationResponse {
    const s = verifiedSession(value?.session, id);
    if (s.status !== "COMPLETED" && s.interviewEvaluationStatus !== "NOT_STARTED") throw new Error("Invalid evaluation lifecycle.");
    if (s.status === "COMPLETED") verifiedCompleted(s, id);
    if (s.interviewEvaluationStatus === "COMPLETED") {
        if (!value.report) throw new Error("Completed report missing.");
        validateReport(value.report, s.totalQuestions);
    } else if (value.report !== null) throw new Error("Unexpected report before evaluation completion.");
    return value;
}
export function evaluationAction(value: InterviewEvaluationResponse | null): "Generate evaluation" | "Retry evaluation" | "Recover persisted evaluation" | null {
    if (value?.session.status !== "COMPLETED" || value.report !== null) return null;
    switch (value.session.interviewEvaluationStatus) {
        case "NOT_STARTED": return "Generate evaluation";
        case "FAILED": return "Retry evaluation";
        case "PROCESSING": return "Recover persisted evaluation";
        default: return null;
    }
}
type EvaluationApi = {
    getEvaluation: (id: string, signal?: AbortSignal) => Promise<InterviewEvaluationResponse>;
    generateEvaluation: (id: string, signal?: AbortSignal) => Promise<InterviewEvaluationResponse>;
};
export async function readEvaluation(api: EvaluationApi, id: string, signal?: AbortSignal) {
    if (!isObjectId(id)) throw new Error("Invalid interview ID.");
    signal?.throwIfAborted();
    const response = await api.getEvaluation(id, signal);
    signal?.throwIfAborted();
    return verifiedEvaluation(response, id);
}
export async function generateEvaluation(api: EvaluationApi, previous: InterviewEvaluationResponse, id: string, signal?: AbortSignal) {
    if (!evaluationAction(verifiedEvaluation(previous, id))) throw new Error("Evaluation action unavailable.");
    signal?.throwIfAborted();
    const value = await api.generateEvaluation(id, signal);
    signal?.throwIfAborted();
    const verified = verifiedEvaluation(value, id);
    if (verified.session.interviewEvaluationStatus !== "COMPLETED" || !verified.report) throw new Error("Evaluation completion not confirmed.");
    return verified;
}
export function evaluationUrl(id: string): string {
    if (!isObjectId(id)) throw new Error("Invalid interview ID.");
    return `/interview/evaluation?interviewSessionId=${encodeURIComponent(id)}`;
}
