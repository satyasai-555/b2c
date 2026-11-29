package org.welhire.b2c.interview.internal.ai.client;

import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.dto.InterviewAnalysisResponse;
import org.welhire.b2c.interview.internal.ai.dto.JdBasedInterviewAnalysisRequest;
import org.welhire.b2c.interview.internal.ai.dto.RoleBasedInterviewAnalysisRequest;

import java.net.URI;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Slf4j
public class InterviewAnalysisClient {

    private final InterviewAnalysisApi interviewAnalysisApi;

    private final URI endpoint;

    private final Validator validator;

    public InterviewAnalysisClient(

            InterviewAnalysisApi interviewAnalysisApi,

            URI endpoint,

            Validator validator
    ) {

        this.interviewAnalysisApi =
                interviewAnalysisApi;

        this.endpoint = endpoint;

        this.validator = validator;
    }

    public InterviewAnalysisResponse analyzeRoleBased(
            RoleBasedInterviewAnalysisRequest request
    ) {

        return execute(

                "ROLE_BASED",

                request == null
                        ? null
                        : request.interviewSessionId(),

                request == null
                        ? null
                        : request.cvId(),

                null,

                () -> {

                    validateRequest(request);

                    if (request.maxExperience()
                            < request.minExperience()) {

                        throw invalidRequest();
                    }

                    return interviewAnalysisApi
                            .analyzeRoleBased(
                                    endpoint,
                                    request
                            );
                }
        );
    }

    public InterviewAnalysisResponse analyzeJdBased(
            JdBasedInterviewAnalysisRequest request
    ) {

        return execute(

                "JD_BASED",

                request == null
                        ? null
                        : request.interviewSessionId(),

                request == null
                        ? null
                        : request.cvId(),

                request == null
                        ? null
                        : request.jdId(),

                () -> {

                    validateRequest(request);

                    return interviewAnalysisApi
                            .analyzeJdBased(
                                    endpoint,
                                    request
                            );
                }
        );
    }

    private InterviewAnalysisResponse execute(
            String interviewType,
            UUID interviewSessionId,
            UUID cvId,
            UUID jdId,
            Supplier<InterviewAnalysisResponse> action
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating AI interview analysis request. " +
                        "interviewType={}, interviewSessionId={}, " +
                        "cvId={}, jdId={}",
                interviewType,
                interviewSessionId,
                cvId,
                jdId
        );

        try {

            InterviewAnalysisResponse response =
                    action.get();

            log.info(
                    "AI interview analysis response received. " +
                            "interviewType={}, interviewSessionId={}",
                    interviewType,
                    interviewSessionId
            );

            validateResponse(response);

            log.info(
                    "AI interview analysis completed successfully. " +
                            "interviewType={}, interviewSessionId={}, " +
                            "cvId={}, jdId={}, " +
                            "totalQuestionsAnalyzed={}, durationMs={}",
                    interviewType,
                    interviewSessionId,
                    cvId,
                    jdId,
                    response.questionByQuestionReview()
                            .totalQuestionsAnalyzed(),
                    elapsedMillis(startTime)
            );

            return response;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "AI interview analysis validation failed. " +
                            "interviewType={}, interviewSessionId={}, " +
                            "cvId={}, jdId={}, errorCode={}, durationMs={}",
                    interviewType,
                    interviewSessionId,
                    cvId,
                    jdId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (ResourceAccessException exception) {

            log.error(
                    "AI interview analysis connection failed. " +
                            "interviewType={}, interviewSessionId={}, " +
                            "cvId={}, jdId={}, exceptionType={}, durationMs={}",
                    interviewType,
                    interviewSessionId,
                    cvId,
                    jdId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new InterviewSessionException(
                    InterviewSessionException.Code
                            .SERVICE_UNAVAILABLE,
                    "AI interview analysis service is unavailable"
            );

        } catch (RestClientResponseException exception) {

            log.error(
                    "AI interview analysis HTTP request failed. " +
                            "interviewType={}, interviewSessionId={}, " +
                            "cvId={}, jdId={}, httpStatus={}, durationMs={}",
                    interviewType,
                    interviewSessionId,
                    cvId,
                    jdId,
                    exception.getStatusCode().value(),
                    elapsedMillis(startTime)
            );

            throw requestFailed();

        } catch (RestClientException exception) {

            log.error(
                    "AI interview analysis response processing failed. " +
                            "interviewType={}, interviewSessionId={}, " +
                            "cvId={}, jdId={}, exceptionType={}, durationMs={}",
                    interviewType,
                    interviewSessionId,
                    cvId,
                    jdId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw requestFailed();

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected AI interview analysis failure. " +
                            "interviewType={}, interviewSessionId={}, " +
                            "cvId={}, jdId={}, exceptionType={}, durationMs={}",
                    interviewType,
                    interviewSessionId,
                    cvId,
                    jdId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw requestFailed();
        }
    }

    private void validateRequest(Object request) {

        if (request == null
                || !validator.validate(request).isEmpty()) {

            throw invalidRequest();
        }
    }

    private void validateResponse(
            InterviewAnalysisResponse response
    ) {

        if (response == null
                || !validator.validate(response).isEmpty()) {

            throw invalidResponse();
        }

        validateQuestionReviews(
                response.questionByQuestionReview()
        );
    }

    private void validateQuestionReviews(
            InterviewAnalysisResponse.QuestionByQuestionReview
                    questionReview
    ) {

        if (questionReview.totalQuestionsAnalyzed()
                != questionReview.questions().size()) {

            throw invalidResponse();
        }

        Set<UUID> questionIds = new HashSet<>();

        for (var question : questionReview.questions()) {

            if (!questionIds.add(
                    question.questionId()
            )) {

                throw invalidResponse();
            }
        }
    }

    private InterviewSessionException invalidRequest() {

        return new InterviewSessionException(
                InterviewSessionException.Code.INVALID_REQUEST,
                "Invalid interview analysis request"
        );
    }

    private InterviewSessionException invalidResponse() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .INTERVIEW_ANALYSIS_REQUEST_FAILED,
                "AI returned an invalid interview analysis response"
        );
    }

    private InterviewSessionException requestFailed() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .INTERVIEW_ANALYSIS_REQUEST_FAILED,
                "Unable to generate interview analysis"
        );
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}