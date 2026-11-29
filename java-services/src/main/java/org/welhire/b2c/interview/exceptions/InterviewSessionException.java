package org.welhire.b2c.interview.exceptions;

import lombok.Getter;

@Getter
public class InterviewSessionException extends RuntimeException {

    private final Code code;

    public InterviewSessionException(
            Code code,
            String message
    ) {

        super(message);
        this.code = code;
    }

    public InterviewSessionException(
            Code code,
            String message,
            Throwable cause
    ) {

        super(message, cause);
        this.code = code;
    }

    public enum Code {
        INVALID_REQUEST,
        CV_NOT_FOUND,
        JD_NOT_FOUND,
        INTERVIEW_SESSION_NOT_FOUND,
        INVALID_SESSION_STATUS,
        SESSION_START_IN_PROGRESS,
        SERVICE_UNAVAILABLE,
        PERSISTENCE_FAILED,
        QUESTION_NOT_FOUND,
        QUESTION_OUT_OF_SEQUENCE,
        ANSWER_ALREADY_SUBMITTED,
        INTERVIEW_ANSWERS_INCOMPLETE,
        SPEECH_TOKEN_REQUEST_FAILED,
        RECORDING_UPLOAD_CONFLICT,
        RECORDING_STORAGE_FAILED,
        NEXT_QUESTION_REQUEST_FAILED,
        NEXT_QUESTION_DECISION_IN_PROGRESS,
        INTERVIEW_ANALYSIS_REQUEST_FAILED,
        INTERVIEW_EVALUATION_IN_PROGRESS,
    }
}