import type { InterviewSessionResponse, QuestionCategory } from "./interviewSession";

export type InterviewPerformance = {
    overallScore: number;
    performanceLevel: string;
};
export type EvaluationSummary = { verdict: string };
export type PerformanceScore = { score: number };
export type PerformanceAtAGlance = {
    overallInterview: PerformanceScore;
    domainKnowledge: PerformanceScore;
};
export type EvaluatedSkill = { skill: string; score: number; level: string };
export type SkillAnalysis = { totalScore: number; skills: EvaluatedSkill[] };
export type EvaluationFeedback = { title: string; description: string };
export type InterviewQuestionReviewResponse = {
    questionId: string;
    category: QuestionCategory;
    skills: string[];
    question: string;
    answerText: string;
    score: number;
    benchmarkIdealAnswer?: string | null;
    keyCriterionChecklistMapped?: string[] | null;
    commonMistake?: string | null;
    conceptsMissed?: string[] | null;
};
export type InterviewEvaluationReport = {
    evaluatedAt: string;
    interviewPerformance: InterviewPerformance;
    summary: EvaluationSummary;
    performanceAtAGlance: PerformanceAtAGlance;
    hardSkills: SkillAnalysis;
    softSkills: SkillAnalysis;
    behavioralSkills: SkillAnalysis;
    whatsWorking: EvaluationFeedback[];
    whatToImprove: EvaluationFeedback[];
    questionByQuestionReview: {
        totalQuestionsAnalyzed: number;
        questions: InterviewQuestionReviewResponse[];
    };
};
export type InterviewEvaluationResponse = {
    session: InterviewSessionResponse;
    report: InterviewEvaluationReport | null;
};
