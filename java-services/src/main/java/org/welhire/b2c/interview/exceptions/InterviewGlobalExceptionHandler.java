package org.welhire.b2c.interview.exceptions;

import org.springframework.web.method.annotation.HandlerMethodValidationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.welhire.b2c.shared.ai.AiServiceError;
import org.welhire.b2c.interview.internal.web.controller.InterviewSessionController;
import org.welhire.b2c.interview.internal.web.controller.JdParsingController;
import org.welhire.b2c.interview.internal.web.controller.InterviewSetupController;

import java.util.Map;

@Slf4j
@RestControllerAdvice(
        assignableTypes = {
                InterviewSetupController.class,
                JdParsingController.class,
                InterviewSessionController.class
        }
)
public class InterviewGlobalExceptionHandler {

    @ExceptionHandler(AiServiceError.class)
    public ResponseEntity<Map<String, String>> handleAiServiceError(AiServiceError exception) {
        return ResponseEntity.status(exception.getStatus())
                .body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(RoleSkillsException.class)
    public ResponseEntity<InterviewError> handleRoleSkillsException(
            RoleSkillsException ex
    ) {

        HttpStatus status = switch (ex.getCode()) {

            case INVALID_REQUEST ->
                    HttpStatus.BAD_REQUEST;

            case SERVICE_UNAVAILABLE, CONNECTION_FAILED ->
                    HttpStatus.SERVICE_UNAVAILABLE;

            case HTTP_ERROR, INVALID_RESPONSE ->
                    HttpStatus.BAD_GATEWAY;
        };

        String message = switch (ex.getCode()) {

            case INVALID_REQUEST ->
                    ex.getMessage();

            case SERVICE_UNAVAILABLE ->
                    "Role skills recommendation service is unavailable";

            case CONNECTION_FAILED ->
                    "Unable to connect to role skills recommendation service";

            case HTTP_ERROR, INVALID_RESPONSE ->
                    "Unable to retrieve role skills recommendations";
        };

        if (status.is5xxServerError()) {

            log.error(
                    "Role skills request failed. errorCode={}, " +
                            "httpStatus={}",
                    ex.getCode(),
                    status.value()
            );

        } else {

            log.warn(
                    "Role skills request rejected. errorCode={}, " +
                            "httpStatus={}",
                    ex.getCode(),
                    status.value()
            );
        }

        return error(
                status,
                ex.getCode().name(),
                message
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<InterviewError> handleValidationException(
            MethodArgumentNotValidException ex
    ) {

        String message = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(fieldError ->
                        fieldError.getField()
                                + ": "
                                + fieldError.getDefaultMessage()
                )
                .distinct()
                .reduce((first, second) ->
                        first + "; " + second
                )
                .orElse("Request validation failed");

        log.warn(
                "Interview request validation failed. " +
                        "errorCount={}, httpStatus=400",
                ex.getBindingResult().getErrorCount()
        );

        return error(
                HttpStatus.BAD_REQUEST,
                "INVALID_REQUEST",
                message
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<InterviewError> handleInvalidRequest(
            HttpMessageNotReadableException ex
    ) {

        log.warn(
                "Invalid interview request received. " +
                        "exceptionType={}, httpStatus=400",
                ex.getClass().getSimpleName()
        );

        return error(
                HttpStatus.BAD_REQUEST,
                "INVALID_REQUEST",
                "Invalid request format or parameter value"
        );
    }

    @ExceptionHandler(JdParsingException.class)
    public ResponseEntity<Map<String, String>> handleJdParsingException(
            JdParsingException exception
    ) {

        HttpStatus status = switch (exception.getCode()) {

            case INVALID_REQUEST, INVALID_FILE ->
                    HttpStatus.BAD_REQUEST;

            case UNSUPPORTED_FILE_TYPE ->
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE;

            case FILE_SIZE_EXCEEDED ->
                    HttpStatus.CONTENT_TOO_LARGE;

            case SERVICE_UNAVAILABLE, CONNECTION_FAILED ->
                    HttpStatus.SERVICE_UNAVAILABLE;

            case HTTP_ERROR, INVALID_RESPONSE ->
                    HttpStatus.BAD_GATEWAY;

            case PERSISTENCE_FAILED ->
                    HttpStatus.INTERNAL_SERVER_ERROR;

            case JD_NOT_FOUND ->
                    HttpStatus.NOT_FOUND;

            case JD_UPDATE_CONFLICT ->
                    HttpStatus.CONFLICT;
        };

        String message = switch (exception.getCode()) {

            case INVALID_REQUEST ->
                    "Invalid job description request";

            case INVALID_FILE ->
                    "Invalid job description file";

            case UNSUPPORTED_FILE_TYPE ->
                    "Only PDF and DOCX files are supported";

            case FILE_SIZE_EXCEEDED ->
                    "Job description file must not exceed 5 MB";

            case SERVICE_UNAVAILABLE, CONNECTION_FAILED ->
                    "Job description parsing service is unavailable";

            case HTTP_ERROR, INVALID_RESPONSE ->
                    "Unable to process job description";

            case PERSISTENCE_FAILED ->
                    "Unable to complete job description operation";

            case JD_NOT_FOUND ->
                    "Job description not found";

            case JD_UPDATE_CONFLICT ->
                    "AI-extracted job description fields cannot be overwritten";
        };

        if (status.is5xxServerError()) {

            log.error(
                    "JD request failed. errorCode={}, httpStatus={}",
                    exception.getCode(),
                    status.value()
            );

        } else {

            log.warn(
                    "JD request rejected. errorCode={}, httpStatus={}",
                    exception.getCode(),
                    status.value()
            );
        }

        return ResponseEntity.status(status)
                .body(Map.of(
                        "code", exception.getCode().name(),
                        "message", message
                ));
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<Map<String, String>> handleMissingRequestPart(
            MissingServletRequestPartException exception
    ) {

        log.warn("Required multipart request part is missing");

        return ResponseEntity.badRequest()
                .body(Map.of(
                        "code", "INVALID_REQUEST",
                        "message", "Required file is missing"
                ));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<InterviewError> handleInvalidParameter(
            HandlerMethodValidationException exception
    ) {
        // Only input violations should be translated to 400.
        if (exception.isForReturnValue()) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR,
                    "INTERNAL_ERROR", "Invalid response");
        }
        return error(HttpStatus.BAD_REQUEST,
                "INVALID_REQUEST", "Invalid request parameter");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleTypeMismatch(
            MethodArgumentTypeMismatchException exception
    ) {

        log.warn("Invalid request parameter type");

        return ResponseEntity.badRequest()
                .body(Map.of(
                        "code", "INVALID_REQUEST",
                        "message", "Invalid request parameter"
                ));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(
            AccessDeniedException exception
    ) {

        log.warn("Candidate operation access denied");

        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of(
                        "code", "ACCESS_DENIED",
                        "message", "Access denied"
                ));
    }

    @ExceptionHandler(InterviewSessionException.class)
    public ResponseEntity<Map<String, String>>
    handleInterviewSessionException(
            InterviewSessionException exception
    ) {

        HttpStatus status = switch (exception.getCode()) {

            case INVALID_REQUEST ->
                    HttpStatus.BAD_REQUEST;

            case CV_NOT_FOUND,
                 JD_NOT_FOUND,
                 INTERVIEW_SESSION_NOT_FOUND,
                 QUESTION_NOT_FOUND ->
                    HttpStatus.NOT_FOUND;

            case INVALID_SESSION_STATUS,
                 SESSION_START_IN_PROGRESS,
                 QUESTION_OUT_OF_SEQUENCE,
                 ANSWER_ALREADY_SUBMITTED,
                 INTERVIEW_ANSWERS_INCOMPLETE,
                 RECORDING_UPLOAD_CONFLICT,
                 NEXT_QUESTION_DECISION_IN_PROGRESS,
                 INTERVIEW_EVALUATION_IN_PROGRESS->
                    HttpStatus.CONFLICT;

            case SERVICE_UNAVAILABLE ->
                    HttpStatus.SERVICE_UNAVAILABLE;

            case SPEECH_TOKEN_REQUEST_FAILED,
                 RECORDING_STORAGE_FAILED,
                 NEXT_QUESTION_REQUEST_FAILED,
                 INTERVIEW_ANALYSIS_REQUEST_FAILED->
                    HttpStatus.BAD_GATEWAY;

            case PERSISTENCE_FAILED ->
                    HttpStatus.INTERNAL_SERVER_ERROR;

        };

        String message = switch (exception.getCode()) {

            case INVALID_REQUEST ->
                    "Invalid interview session request";

            case CV_NOT_FOUND ->
                    "Parsed CV not found";

            case JD_NOT_FOUND ->
                    "Job description not found";

            case INTERVIEW_SESSION_NOT_FOUND ->
                    "Interview session not found";

            case INVALID_SESSION_STATUS ->
                    "Operation is not allowed in the current session status";

            case SESSION_START_IN_PROGRESS ->
                    "Interview session initialization is in progress";

            case SERVICE_UNAVAILABLE ->
                    "Interview service is temporarily unavailable";

            case PERSISTENCE_FAILED ->
                    "Unable to process interview session";

            case QUESTION_NOT_FOUND ->
                    "Interview question not found";

            case QUESTION_OUT_OF_SEQUENCE ->
                    "Only the current interview question can be answered";

            case ANSWER_ALREADY_SUBMITTED ->
                    "An answer has already been submitted for this question";

            case INTERVIEW_ANSWERS_INCOMPLETE ->
                    "All interview questions must be answered";

            case SPEECH_TOKEN_REQUEST_FAILED ->
                    "Unable to obtain speech authorization token";

            case RECORDING_UPLOAD_CONFLICT ->
                    "Recording upload is incomplete or conflicts with existing data";

            case RECORDING_STORAGE_FAILED ->
                    "Interview recording storage is unavailable";

            case NEXT_QUESTION_REQUEST_FAILED ->
                    "Unable to retrieve next interview question";

            case NEXT_QUESTION_DECISION_IN_PROGRESS ->
                    "A next question decision is already being processed";

            case INTERVIEW_ANALYSIS_REQUEST_FAILED ->
                    "Unable to generate interview analysis";

            case INTERVIEW_EVALUATION_IN_PROGRESS ->
                    "Interview evaluation is already in progress";
        };

        log.warn(
                "Interview session exception handled. " +
                        "errorCode={}, httpStatus={}",
                exception.getCode(),
                status.value()
        );

        return ResponseEntity
                .status(status)
                .body(
                        Map.of(
                                "code", exception.getCode().name(),
                                "message", message
                        )
                );
    }

    @ExceptionHandler(QuestionGenerationException.class)
    public ResponseEntity<Map<String, String>>
    handleQuestionGenerationException(
            QuestionGenerationException exception
    ) {

        HttpStatus status = switch (exception.getCode()) {

            case INVALID_REQUEST ->
                    HttpStatus.BAD_REQUEST;

            case CV_NOT_FOUND,
                 JD_NOT_FOUND ->
                    HttpStatus.NOT_FOUND;

            case SERVICE_UNAVAILABLE,
                 CONNECTION_FAILED ->
                    HttpStatus.SERVICE_UNAVAILABLE;

            case HTTP_ERROR,
                 INVALID_RESPONSE ->
                    HttpStatus.BAD_GATEWAY;

            case PERSISTENCE_FAILED ->
                    HttpStatus.INTERNAL_SERVER_ERROR;
        };

        String message = switch (exception.getCode()) {

            case INVALID_REQUEST ->
                    "Invalid question generation request";

            case CV_NOT_FOUND ->
                    "Parsed CV not found";

            case JD_NOT_FOUND ->
                    "Job description not found";

            case SERVICE_UNAVAILABLE,
                 CONNECTION_FAILED ->
                    "Question generation service is unavailable";

            case HTTP_ERROR,
                 INVALID_RESPONSE ->
                    "Unable to generate interview questions";

            case PERSISTENCE_FAILED ->
                    "Unable to persist interview questions";
        };

        log.warn(
                "Question generation exception handled. " +
                        "errorCode={}, httpStatus={}",
                exception.getCode(),
                status.value()
        );

        return ResponseEntity
                .status(status)
                .body(
                        Map.of(
                                "code", exception.getCode().name(),
                                "message", message
                        )
                );
    }

    private ResponseEntity<InterviewError> error(
            HttpStatus status,
            String code,
            String message
    ) {

        log.debug(
                "Building interview error response. " +
                        "errorCode={}, httpStatus={}",
                code,
                status.value()
        );

        return ResponseEntity.status(status)
                .body(new InterviewError(code, message));
    }

    public record InterviewError(
            String code,
            String message
    ) {
    }
}
