package org.welhire.b2c.interview.internal.ai.client;

import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionRequest;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionResponse;

import java.net.URI;
import java.util.concurrent.TimeUnit;

@Slf4j
public class NextQuestionClient {

    private final NextQuestionApi nextQuestionApi;
    private final URI endpoint;
    private final Validator validator;

    public NextQuestionClient(
            NextQuestionApi nextQuestionApi,
            URI endpoint,
            Validator validator
    ) {

        this.nextQuestionApi = nextQuestionApi;

        this.endpoint = endpoint;

        this.validator = validator;
    }

    public NextQuestionResponse getNextQuestion(
            NextQuestionRequest request
    ) {

        long startTime = System.nanoTime();

        String interviewSessionId =
                request == null
                        ? null
                        : request.interviewSessionId();

        String questionId =
                request == null
                        ? null
                        : request.questionId();

        log.info(
                "Initiating AI next question request. " +
                        "interviewSessionId={}, questionId={}",
                interviewSessionId,
                questionId
        );

        try {

            validateRequest(request);

            NextQuestionResponse response =
                    nextQuestionApi.getNextQuestion(
                            endpoint,
                            request
                    );

            validateResponse(request, response);

            log.info(
                    "AI next question request completed successfully. " +
                            "interviewSessionId={}, questionId={}, " +
                            "followUp={}, nextQuestionId={}, " +
                            "parentQuestionId={}, durationMs={}",
                    interviewSessionId,
                    questionId,
                    response.followUp(),
                    response.questionId(),
                    response.parentQuestionId(),
                    elapsedMillis(startTime)
            );

            return response;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "AI next question validation failed. " +
                            "interviewSessionId={}, questionId={}, " +
                            "errorCode={}, durationMs={}",
                    interviewSessionId,
                    questionId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (ResourceAccessException exception) {

            log.error(
                    "AI next question connection failed. " +
                            "interviewSessionId={}, questionId={}, " +
                            "exceptionType={}, durationMs={}",
                    interviewSessionId,
                    questionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new InterviewSessionException(
                    InterviewSessionException.Code.SERVICE_UNAVAILABLE,
                    "AI next question service is unavailable"
            );

        } catch (RestClientResponseException exception) {

            log.error(
                    "AI next question HTTP request failed. " +
                            "interviewSessionId={}, questionId={}, " +
                            "httpStatus={}, durationMs={}",
                    interviewSessionId,
                    questionId,
                    exception.getStatusCode().value(),
                    elapsedMillis(startTime)
            );

            throw requestFailed();

        } catch (RestClientException exception) {

            log.error(
                    "AI next question response processing failed. " +
                            "interviewSessionId={}, questionId={}, " +
                            "exceptionType={}, durationMs={}",
                    interviewSessionId,
                    questionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw requestFailed();

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected AI next question request failure. " +
                            "interviewSessionId={}, questionId={}, " +
                            "exceptionType={}, durationMs={}",
                    interviewSessionId,
                    questionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw exception;
        }
    }

    private void validateRequest(
            NextQuestionRequest request
    ) {

        if (request == null
                || !validator.validate(request).isEmpty()) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.INVALID_REQUEST,
                    "Invalid AI next question request"
            );
        }
    }

    private void validateResponse(
            NextQuestionRequest request,
            NextQuestionResponse response
    ) {

        if (response == null || response.followUp() == null) {

            throw invalidResponse();
        }

        if (response.followUp()) {

            validateFollowUpResponse(
                    request,
                    response
            );

        } else {

            validateNextQuestionResponse(
                    request,
                    response
            );
        }
    }

    private void validateFollowUpResponse(
            NextQuestionRequest request,
            NextQuestionResponse response
    ) {

        if (response.parentQuestionId() == null
                || !request.questionId().equals(
                response.parentQuestionId()
        )
                || response.questionId() != null
                || !hasQuestionText(response.question())) {

            throw invalidResponse();
        }
    }

    private void validateNextQuestionResponse(
            NextQuestionRequest request,
            NextQuestionResponse response
    ) {

        if (response.parentQuestionId() != null) {

            throw invalidResponse();
        }

        /*
         * Proposed terminal response:
         * followUp=false, no question ID and no question text.
         */
        if (response.questionId() == null) {

            if (hasQuestionText(response.question())) {

                throw invalidResponse();
            }

            return;
        }

        /*
         * A next main question must have an identifier
         * different from the current parent question.
         */
        if (!response.questionId().matches("[0-9a-f]{24}")
                || request.questionId().equals(response.questionId())
                || !hasQuestionText(response.question())) {

            throw invalidResponse();
        }
    }

    private boolean hasQuestionText(String question) {

        return question != null && !question.isBlank();
    }

    private InterviewSessionException invalidResponse() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .NEXT_QUESTION_REQUEST_FAILED,
                "AI returned an invalid next question response"
        );
    }

    private InterviewSessionException requestFailed() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .NEXT_QUESTION_REQUEST_FAILED,
                "Unable to retrieve next interview question"
        );
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}