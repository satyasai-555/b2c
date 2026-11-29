export type InterviewType = "ROLE_BASED" | "JD_BASED";
export type InterviewStatus =
    | "CONFIGURED" | "STARTING" | "STARTED" | "START_FAILED"
    | "IN_PROGRESS" | "COMPLETED" | "TERMINATED";
export type InterviewEvaluationStatus =
    | "NOT_STARTED" | "PROCESSING" | "COMPLETED" | "FAILED";
export type QuestionCategory =
    | "TECHNICAL_SKILL" | "SOFT_SKILL" | "BEHAVIORAL_COMPETENCY";

export type InterviewSessionRequest = {
    cvId: string;
    selectedSkills: string[];
} & (
    | {
    interviewType: "ROLE_BASED";
    jdId: null;
    targetRole: string;
    minExperience: number;
    maxExperience: number;
}
    | {
    interviewType: "JD_BASED";
    jdId: string;
    targetRole: null;
    minExperience: null;
    maxExperience: null;
}
    );

export type InterviewSessionResponse = {
    interviewSessionId: string;
    cvId: string;
    jdId: string | null;
    interviewType: InterviewType;
    targetRole: string | null;
    minExperience: number | null;
    maxExperience: number | null;
    selectedSkills: string[];
    status: InterviewStatus;
    totalQuestions: number | null;
    createdAt: string;
    updatedAt: string;
    startedAt: string | null;
    completedAt: string | null;
    terminatedAt: string | null;
    interviewEvaluationStatus: InterviewEvaluationStatus;
};

export type InterviewQuestionResponse = {
    questionId: string;
    sequenceNumber: number;
    category: QuestionCategory;
    question: string;
    skills: string[];
    followUp: boolean;
    answerToken: string;
};

export type InterviewStartResponse = {
    session: InterviewSessionResponse;
    firstQuestion: InterviewQuestionResponse;
};

export type InterviewAnswerRequest = {
    questionId: string;
    // null is reserved for an explicit replay/retry, not a new answer.
    answerText: string | null;
    answerToken: string;
};

export type InterviewProgressResponse = {
    interviewSessionId: string;
    status: InterviewStatus;
    totalQuestions: number;
    answeredQuestions: number;
    allQuestionsAnswered: boolean;
    currentQuestion: InterviewQuestionResponse | null;
    nextQuestionDecisionPending: boolean;
};
