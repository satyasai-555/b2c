package org.welhire.b2c.interview.exceptions;

import lombok.Getter;

@Getter
public class RoleSkillsException extends RuntimeException {

    private final Code code;

    public RoleSkillsException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public RoleSkillsException(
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
        INVALID_RESPONSE
    }
}