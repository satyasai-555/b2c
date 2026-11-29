package org.welhire.b2c.interview.exceptions;

import lombok.Getter;

@Getter
public class JdParsingException extends RuntimeException {

    private final Code code;

    public JdParsingException(
            Code code,
            String message
    ) {
        super(message);
        this.code = code;
    }

    public JdParsingException(
            Code code,
            String message,
            Throwable cause
    ) {
        super(message, cause);
        this.code = code;
    }

    public enum Code {

        INVALID_REQUEST,
        INVALID_FILE,
        UNSUPPORTED_FILE_TYPE,
        FILE_SIZE_EXCEEDED,
        SERVICE_UNAVAILABLE,
        CONNECTION_FAILED,
        HTTP_ERROR,
        INVALID_RESPONSE,
        PERSISTENCE_FAILED,
        JD_NOT_FOUND,
        JD_UPDATE_CONFLICT
    }
}