package org.welhire.b2c.interview.exceptions;

import lombok.Getter;

@Getter
public class QuestionGenerationException
        extends RuntimeException {

    private final Code code;

    public QuestionGenerationException(
            Code code,
            String message
    ) {

        super(message);
        this.code = code;
    }

    public QuestionGenerationException(
            Code code,
            String message,
            Throwable cause
    ) {

        super(message, cause);
        this.code = code;
    }

    public enum Code {
        INVALID_REQUEST,
        SERVICE_UNAVAILABLE,
        CONNECTION_FAILED,
        HTTP_ERROR,
        INVALID_RESPONSE,
        CV_NOT_FOUND,
        JD_NOT_FOUND,
        PERSISTENCE_FAILED
    }
}