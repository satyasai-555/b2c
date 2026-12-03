import { isObjectId, isUuid } from "../lib/identifiers";
import type { RoleSkillsRequest, RoleSkillsResponse } from "../features/interview/types/interviewSetup";
import type {
    InterviewSessionRequest, InterviewSessionResponse, InterviewStartResponse,
    InterviewAnswerRequest, InterviewProgressResponse
} from "../features/interview/types/interviewSession";
import type { InterviewEvaluationResponse } from "../features/interview/types/interviewEvaluation";
import type {
    RecordingType, RecordingUploadRequest, RecordingUploadResponse,
    RecordingCompleteRequest, SpeechTokenResponse
} from "../features/interview/types/interviewRecording";

import { JD_FIELD_LIMITS, MAX_JD_TEXT_LENGTH, MAX_JD_FILE_BYTES } from "../features/interview/types/interviewJd";
import type { JdEditableField, JdTextParsingRequest, ParsedJdResponse, UpdateJdRequest } from "../features/interview/types/interviewJd";

export class InterviewApiError extends Error {
    constructor(
        public readonly status: number,
        public readonly code: string,
        message: string
    ) {
        super(message);
        this.name = "InterviewApiError";
    }
}

const BASE = "/api/v1/interview";
const JD_BASE = "/api/v1/jds";

function sessionPath(id: string): string {
    if (!isObjectId(id)) {
        throw new InterviewApiError(0, "INVALID_REQUEST", "Invalid interview session ID.");
    }
    return `${BASE}/${id}`;
}

function recordingPath(id: string, type: RecordingType): string {
    if (type !== "AUDIO" && type !== "VIDEO") {
        throw new InterviewApiError(0, "INVALID_REQUEST", "Invalid recording type.");
    }
    return `${sessionPath(id)}/recordings/${type}`;
}

function jdPath(id: string): string {
    if (!isObjectId(id)) {
        throw new InterviewApiError(0, "INVALID_REQUEST", "Invalid job description ID.");
    }
    return `${JD_BASE}/${id}`;
}

function jdTextBody(payload: JdTextParsingRequest): JdTextParsingRequest {
    const text = payload?.jobDescriptionText;
    if (typeof text !== "string" || !text.trim() || text.length > MAX_JD_TEXT_LENGTH) {
        throw new InterviewApiError(0, "INVALID_REQUEST", "Enter a job description of 1 to 20,000 characters.");
    }
    return { jobDescriptionText: text };
}

function jdFileBody(file: File): FormData {
    if (typeof File === "undefined" || !(file instanceof File) || file.size === 0) {
        throw new InterviewApiError(0, "INVALID_FILE", "Select a nonempty job description file.");
    }
    if (file.size > MAX_JD_FILE_BYTES) {
        throw new InterviewApiError(0, "FILE_SIZE_EXCEEDED", "Job description file must not exceed 5 MiB.");
    }
    const name = file.name.toLowerCase();
    const expected = name.endsWith(".pdf") ? "application/pdf"
        : name.endsWith(".docx") ? "application/vnd.openxmlformats-officedocument.wordprocessingml.document" : null;
    const mime = file.type.split(";", 1)[0].trim().toLowerCase();
    if (!expected || (mime && mime !== "application/octet-stream" && mime !== expected)) {
        throw new InterviewApiError(0, "UNSUPPORTED_FILE_TYPE", "Only PDF and DOCX files are supported.");
    }
    // Binary signatures and DOCX archive safety are checked by Java.
    const data = new FormData();
    data.append("file", file);
    return data;
}

function jdUpdateBody(payload: UpdateJdRequest): UpdateJdRequest {
    if (!payload || typeof payload !== "object" || Array.isArray(payload)) {
        throw new InterviewApiError(0, "INVALID_REQUEST", "Provide job description details to update.");
    }
    const body: UpdateJdRequest = {};
    for (const [key, value] of Object.entries(payload)) {
        if (!Object.prototype.hasOwnProperty.call(JD_FIELD_LIMITS, key)) {
            throw new InterviewApiError(0, "INVALID_REQUEST", "Unsupported job description field.");
        }
        if (value === null || value === undefined) continue;
        const field = key as JdEditableField;
        if (typeof value !== "string" || !value.trim() || value.length > JD_FIELD_LIMITS[field]) {
            throw new InterviewApiError(0, "INVALID_REQUEST", "Job description update contains an invalid value.");
        }
        body[field] = value.trim();
    }
    if (!Object.keys(body).length) {
        throw new InterviewApiError(0, "INVALID_REQUEST", "Provide at least one job description field to update.");
    }
    return body;
}

/** Validate and project only the existing candidate-facing Java DTO fields. */
function verifiedJd(data: unknown, expectedId?: string): ParsedJdResponse {
    const invalid = () => new InterviewApiError(200, "INVALID_RESPONSE", "The job description service returned invalid details. Check the persisted state before repeating an update.");
    if (data === null || typeof data !== "object" || Array.isArray(data)) throw invalid();
    const record = data as Record<string, unknown>;
    const id = record.jdId;
    if (!isObjectId(id) || (expectedId !== undefined && id !== expectedId)) throw invalid();
    const context = {} as Record<JdEditableField, string | null>;
    for (const field of Object.keys(JD_FIELD_LIMITS) as JdEditableField[]) {
        const value = record[field];
        if (value !== null && typeof value !== "string") throw invalid();
        // Do not turn an absent or blank populated value into a candidate-editable null.
        context[field] = value;
    }
    function skills(value: unknown, allowEmpty: boolean): string[] {
        if (!Array.isArray(value) || (!allowEmpty && value.length === 0)
            || !value.every(item => typeof item === "string" && item.trim().length > 0)) throw invalid();
        return [...value];
    }
    return { jdId: id, ...context, suggestedSkills: skills(record.suggestedSkills, false), alsoConsider: skills(record.alsoConsider, true) };
}

function safeMessage(status: number, code: string, jd: boolean): string {
    if (jd && status !== 401 && status !== 403) {
        switch (code) {
            case "INVALID_REQUEST": return "The job description request is invalid.";
            case "INVALID_FILE": return "The job description file is invalid.";
            case "UNSUPPORTED_FILE_TYPE": return "Only PDF and DOCX files are supported.";
            case "FILE_SIZE_EXCEEDED": return "Job description file must not exceed 5 MiB.";
            case "JD_NOT_FOUND": return "The job description was not found.";
            case "JD_UPDATE_CONFLICT": return "The job description has changed or contains read-only fields. Retrieve the latest details before editing.";
            case "HTTP_ERROR": case "INVALID_RESPONSE": return "Unable to process the job description.";
            case "SERVICE_UNAVAILABLE": case "CONNECTION_FAILED": return "The job description service is temporarily unavailable.";
            case "PERSISTENCE_FAILED": return "Unable to confirm the job description operation. Check the persisted state before repeating it.";
        }
        if (status === 415) return "Only PDF and DOCX files are supported.";
    }
    switch (code) {
        case "INTERVIEW_EVALUATION_IN_PROGRESS": return "Interview evaluation is still in progress.";
        case "SESSION_START_IN_PROGRESS": return "Interview is already starting.";
        case "NEXT_QUESTION_DECISION_IN_PROGRESS": return "The next question is still being determined.";
        case "INTERVIEW_ANSWERS_INCOMPLETE": return "Complete the interview answers before finishing.";
        case "INVALID_SESSION_STATUS": return "This action is not available in the current interview state.";
        case "RECORDING_UPLOAD_CONFLICT": return "The recording could not be verified.";
    }
    switch (status) {
        case 400: return "The interview request is invalid.";
        case 401: return "Please sign in again to continue.";
        case 403: return "You do not have permission to perform this action.";
        case 404: return "The requested interview resource was not found.";
        case 409: return "This action conflicts with the current interview state.";
        case 413: return "The uploaded file is too large.";
        case 429: return "Too many requests. Please try again later.";
        case 502: case 503: case 504: return "The interview service is temporarily unavailable.";
        default: return "The interview request could not be completed.";
    }
}

async function readError(response: Response, jd: boolean): Promise<InterviewApiError> {
    const body: unknown = await response.json().catch(() => null);
    let code = "REQUEST_FAILED";
    if (body !== null && typeof body === "object" && "code" in body
        && typeof body.code === "string" && /^[A-Z][A-Z0-9_]{0,99}$/.test(body.code)) {
        code = body.code;
    }
    // Never expose arbitrary backend exception text or response bodies to the UI.
    return new InterviewApiError(response.status, code, safeMessage(response.status, code, jd));
}

/** All operations are single-attempt. Abort does not cancel committed backend work. */
export function createInterviewApi(
    getAccessToken: () => Promise<string>,
    baseUrl: string,
    fetcher: typeof fetch = (...args) => fetch(...args)
) {
    const base = baseUrl.trim().replace(/\/+$/, "");

    async function request<T>(path: string, method: "GET" | "POST" | "PATCH", body: unknown, signal?: AbortSignal): Promise<T> {
        signal?.throwIfAborted();
        let token: string;
        try {
            token = await getAccessToken();
            if (!token) throw new Error("Missing token");
        } catch {
            signal?.throwIfAborted();
            throw new InterviewApiError(0, "ACCESS_TOKEN_UNAVAILABLE", "Unable to authenticate. Please sign in again.");
        }
        signal?.throwIfAborted();
        const headers = new Headers({ Authorization: `Bearer ${token}`, Accept: "application/json" });
        const hasBody = body !== undefined;
        const multipart = typeof FormData !== "undefined" && body instanceof FormData;
        if (hasBody && !multipart) headers.set("Content-Type", "application/json");
        let response: Response;
        try {
            response = await fetcher(`${base}${path}`, {
                method, headers, credentials: "omit", cache: "no-store", redirect: "error",
                body: multipart ? body : hasBody ? JSON.stringify(body) : undefined, signal
            });
        } catch {
            signal?.throwIfAborted();
            throw new InterviewApiError(0, "NETWORK_ERROR", "Unable to reach the interview service. Check the interview status before repeating an action.");
        }
        if (!response.ok) {
            const error = await readError(response, path.startsWith(`${JD_BASE}/`));
            signal?.throwIfAborted();
            throw error;
        }
        try {
            const data: unknown = await response.json();
            signal?.throwIfAborted();
            if (data === null || typeof data !== "object" || Array.isArray(data)) {
                throw new Error("Expected JSON object");
            }
            return data as T;
        } catch {
            signal?.throwIfAborted();
            throw new InterviewApiError(response.status, "INVALID_RESPONSE", "The interview service returned an invalid response.");
        }
    }

    const get = <T>(path: string, signal?: AbortSignal) => request<T>(path, "GET", undefined, signal);
    const post = <T>(path: string, body?: unknown, signal?: AbortSignal) => request<T>(path, "POST", body, signal);

    function checkedSetup(
        payload: InterviewSessionRequest
    ): InterviewSessionRequest {

        if (!payload) {
            throw new InterviewApiError(
                0,
                "INVALID_REQUEST",
                "Interview configuration is required."
            );
        }

        if (payload.interviewType === "ROLE_BASED") {

            if (payload.jdId !== null) {
                throw new InterviewApiError(
                    0,
                    "INVALID_REQUEST",
                    "JD ID is not applicable to role-based interviews."
                );
            }

            return {
                interviewType: "ROLE_BASED",
                jdId: null,
                targetRole: payload.targetRole,
                minExperience: payload.minExperience,
                maxExperience: payload.maxExperience,
                selectedSkills: payload.selectedSkills
            };
        }

        if (payload.interviewType === "JD_BASED") {

            if (!isObjectId(payload.jdId)) {
                throw new InterviewApiError(
                    0,
                    "INVALID_REQUEST",
                    "Invalid job description ID."
                );
            }

            return {
                interviewType: "JD_BASED",
                jdId: payload.jdId,
                targetRole: null,
                minExperience: null,
                maxExperience: null,
                selectedSkills: payload.selectedSkills
            };
        }

        throw new InterviewApiError(
            0,
            "INVALID_REQUEST",
            "Invalid interview type."
        );
    }
    function checkedAnswer(payload: InterviewAnswerRequest): InterviewAnswerRequest {
        if (!isObjectId(payload?.questionId) || !isUuid(payload.answerToken)) {
            throw new InterviewApiError(0, "INVALID_REQUEST", "Invalid question ID or answer token.");
        }
        return payload;
    }
    return {
        parseJdText: (payload: JdTextParsingRequest, signal?: AbortSignal) =>
            post<unknown>(`${JD_BASE}/parse`, jdTextBody(payload), signal).then(data => verifiedJd(data)),
        parseJdFile: (file: File, signal?: AbortSignal) =>
            post<unknown>(`${JD_BASE}/parse`, jdFileBody(file), signal).then(data => verifiedJd(data)),
        getJd: (id: string, signal?: AbortSignal) =>
            get<unknown>(jdPath(id), signal).then(data => verifiedJd(data, id)),
        updateJd: (id: string, payload: UpdateJdRequest, signal?: AbortSignal) =>
            request<unknown>(jdPath(id), "PATCH", jdUpdateBody(payload), signal).then(data => verifiedJd(data, id)),
        recommendRoleSkills: (payload: RoleSkillsRequest, signal?: AbortSignal) =>
            post<RoleSkillsResponse>("/api/v1/interview-setups/role-skills", payload, signal),
        createSession: (payload: InterviewSessionRequest, signal?: AbortSignal) =>
            post<InterviewSessionResponse>(BASE, checkedSetup(payload), signal),
        getSession: (id: string, signal?: AbortSignal) =>
            get<InterviewSessionResponse>(sessionPath(id), signal),
        startSession: (id: string, signal?: AbortSignal) =>
            post<InterviewStartResponse>(`${sessionPath(id)}/start`, undefined, signal),
        getCurrentQuestion: (id: string, signal?: AbortSignal) =>
            get<InterviewProgressResponse>(`${sessionPath(id)}/questions/current`, signal),
        submitAnswer: (id: string, payload: InterviewAnswerRequest, signal?: AbortSignal) =>
            post<InterviewProgressResponse>(`${sessionPath(id)}/answers`, checkedAnswer(payload), signal),
        completeSession: (id: string, signal?: AbortSignal) =>
            post<InterviewSessionResponse>(`${sessionPath(id)}/complete`, undefined, signal),
        terminateSession: (id: string, signal?: AbortSignal) =>
            post<InterviewSessionResponse>(`${sessionPath(id)}/terminate`, undefined, signal),
        getSpeechToken: (id: string, signal?: AbortSignal) =>
            post<SpeechTokenResponse>(`${sessionPath(id)}/speech-token`, undefined, signal),
        createRecordingUpload: (id: string, type: RecordingType, payload: RecordingUploadRequest, signal?: AbortSignal) =>
            post<RecordingUploadResponse>(`${recordingPath(id, type)}/upload`, payload, signal),
        completeRecordingUpload: (id: string, type: RecordingType, payload: RecordingCompleteRequest, signal?: AbortSignal) =>
            post<InterviewSessionResponse>(`${recordingPath(id, type)}/complete`, payload, signal),
        generateEvaluation: (id: string, signal?: AbortSignal) =>
            post<InterviewEvaluationResponse>(`${sessionPath(id)}/evaluation`, undefined, signal),
        getEvaluation: (id: string, signal?: AbortSignal) =>
            get<InterviewEvaluationResponse>(`${sessionPath(id)}/evaluation`, signal)
    };
}
