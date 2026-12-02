import { getValidAccessToken } from "./keycloak";
import { createInterviewApi } from "./interviewApi";

// Preserve the existing public API and error-class import.
export { InterviewApiError } from "./interviewApi";

export const interviewApiClient = createInterviewApi(
    import.meta.env.DEV && import.meta.env.VITE_LOCAL_INTERVIEW_TEST_BYPASS === "true"
        ? async () => "local-interview-test"
        : getValidAccessToken,
    import.meta.env.VITE_JAVA_API_BASE_URL ?? "http://localhost:9001"
);
