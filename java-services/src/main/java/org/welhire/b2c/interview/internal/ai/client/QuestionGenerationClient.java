package org.welhire.b2c.interview.internal.ai.client;

import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.exceptions.QuestionGenerationException;
import org.welhire.b2c.interview.internal.ai.dto.JdBasedQuestionGenerationRequest;
import org.welhire.b2c.interview.internal.ai.dto.QuestionGenerationResponse;
import org.welhire.b2c.interview.internal.ai.dto.RoleBasedQuestionGenerationRequest;

import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Slf4j
public class QuestionGenerationClient {

    private final QuestionGenerationApi questionGenerationApi;
    private final URI roleBasedEndpoint;
    private final URI jdBasedEndpoint;
    private final Validator validator;

    public QuestionGenerationClient(
            QuestionGenerationApi questionGenerationApi,
            URI roleBasedEndpoint,
            URI jdBasedEndpoint,
            Validator validator
    ) {

        this.questionGenerationApi =
                Objects.requireNonNull(questionGenerationApi);

        this.roleBasedEndpoint =
                Objects.requireNonNull(roleBasedEndpoint);

        this.jdBasedEndpoint =
                Objects.requireNonNull(jdBasedEndpoint);

        this.validator =
                Objects.requireNonNull(validator);

        log.info(
                "Question generation client initialized successfully"
        );
    }

    public QuestionGenerationResponse generateRoleBased(
            RoleBasedQuestionGenerationRequest request
    ) {

        UUID cvId = request != null
                ? request.cvId()
                : null;

        return executeGeneration(
                InterviewType.ROLE_BASED,
                cvId,
                null,
                () -> {
                    if (request == null) {
                        throw invalidRequest(
                                "Question generation request is required"
                        );
                    }
                    validateRoleBasedRequest(request);

                    log.debug(
                            "Role-based question generation request validated. " +
                                    "cvId={}, selectedSkillsCount={}",
                            request.cvId(),
                            request.selectedSkills().size()
                    );

                    return questionGenerationApi.generateRoleBased(
                            roleBasedEndpoint,
                            request
                    );
                }
        );
    }

    public QuestionGenerationResponse generateJdBased(
            JdBasedQuestionGenerationRequest request
    ) {

        UUID cvId = request != null
                ? request.cvId()
                : null;

        UUID jdId = request != null
                ? request.jdId()
                : null;

        return executeGeneration(
                InterviewType.JD_BASED,
                cvId,
                jdId,
                () -> {
                    if (request == null) {
                        throw  invalidRequest(
                                "Question generation request is required"
                        );
                    }
                    validateJdBasedRequest(request);

                    log.debug(
                            "JD-based question generation request validated. " +
                                    "cvId={}, jdId={}, selectedSkillsCount={}",
                            request.cvId(),
                            request.jdId(),
                            request.selectedSkills().size()
                    );

                    return questionGenerationApi.generateJdBased(
                            jdBasedEndpoint,
                            request
                    );
                }
        );
    }

    private QuestionGenerationResponse executeGeneration(
            InterviewType interviewType,
            UUID cvId,
            UUID jdId,
            Supplier<QuestionGenerationResponse> generationOperation
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating question generation. " +
                        "interviewType={}, cvId={}, jdId={}",
                interviewType,
                cvId,
                jdId
        );

        try {

            QuestionGenerationResponse response =
                    generationOperation.get();

            log.debug(
                    "Question generation AI response received. " +
                            "interviewType={}, cvId={}, jdId={}",
                    interviewType,
                    cvId,
                    jdId
            );

            validateResponse(response);

            int technicalQuestionsCount =
                    response.technicalSkillQuestions().size();

            int softSkillQuestionsCount =
                    response.softSkillQuestions().size();

            int behavioralQuestionsCount =
                    response.behavioralCompetencyQuestions().size();

            int totalQuestionsCount =
                    technicalQuestionsCount
                            + softSkillQuestionsCount
                            + behavioralQuestionsCount;

            log.info(
                    "Question generation completed successfully. " +
                            "interviewType={}, cvId={}, jdId={}, " +
                            "technicalQuestionsCount={}, " +
                            "softSkillQuestionsCount={}, " +
                            "behavioralQuestionsCount={}, " +
                            "totalQuestionsCount={}, durationMs={}",
                    interviewType,
                    cvId,
                    jdId,
                    technicalQuestionsCount,
                    softSkillQuestionsCount,
                    behavioralQuestionsCount,
                    totalQuestionsCount,
                    elapsedMillis(startTime)
            );

            return response;

        } catch (QuestionGenerationException exception) {

            log.warn(
                    "Question generation failed. " +
                            "interviewType={}, cvId={}, jdId={}, " +
                            "errorCode={}, durationMs={}",
                    interviewType,
                    cvId,
                    jdId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (ResourceAccessException exception) {

            log.error(
                    "Question generation AI connection failed. " +
                            "interviewType={}, cvId={}, jdId={}, " +
                            "exceptionType={}, durationMs={}",
                    interviewType,
                    cvId,
                    jdId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new QuestionGenerationException(
                    QuestionGenerationException.Code.CONNECTION_FAILED,
                    "Unable to connect to question generation service",
                    exception
            );

        } catch (RestClientResponseException exception) {

            log.error(
                    "Question generation AI HTTP request failed. " +
                            "interviewType={}, cvId={}, jdId={}, " +
                            "httpStatus={}, durationMs={}",
                    interviewType,
                    cvId,
                    jdId,
                    exception.getStatusCode().value(),
                    elapsedMillis(startTime)
            );

            throw new QuestionGenerationException(
                    QuestionGenerationException.Code.HTTP_ERROR,
                    "Question generation service returned an error",
                    exception
            );

        } catch (RestClientException exception) {

            log.error(
                    "Question generation AI response processing failed. " +
                            "interviewType={}, cvId={}, jdId={}, " +
                            "exceptionType={}, durationMs={}",
                    interviewType,
                    cvId,
                    jdId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new QuestionGenerationException(
                    QuestionGenerationException.Code.INVALID_RESPONSE,
                    "Unable to process question generation response",
                    exception
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected question generation failure. " +
                            "interviewType={}, cvId={}, jdId={}, " +
                            "exceptionType={}, durationMs={}",
                    interviewType,
                    cvId,
                    jdId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw exception;
        }
    }

    private void validateRoleBasedRequest(
            RoleBasedQuestionGenerationRequest request
    ) {

        validateRequest(request);

        if (request.interviewType() != InterviewType.ROLE_BASED) {

            throw invalidRequest(
                    "Interview type must be ROLE_BASED"
            );
        }

        if (request.maxExperience() != null
                && request.maxExperience() < request.minExperience()) {

            throw invalidRequest(
                    "Maximum experience must be greater than " +
                            "or equal to minimum experience"
            );
        }

        validateSelectedSkills(request.selectedSkills());
    }

    private void validateJdBasedRequest(
            JdBasedQuestionGenerationRequest request
    ) {

        validateRequest(request);

        if (request.interviewType() != InterviewType.JD_BASED) {

            throw invalidRequest(
                    "Interview type must be JD_BASED"
            );
        }

        validateSelectedSkills(request.selectedSkills());
    }

    private void validateRequest(Object request) {

        var violations = validator.validate(request);

        if (!violations.isEmpty()) {

            log.debug(
                    "Question generation request validation failed. " +
                            "violationCount={}",
                    violations.size()
            );

            throw invalidRequest(
                    "Invalid question generation request"
            );
        }
    }

    private void validateSelectedSkills(List<String> selectedSkills) {

        Set<String> uniqueSkills = new HashSet<>();

        for (String skill : selectedSkills) {

            String normalizedSkill = skill.strip()
                    .toLowerCase(Locale.ROOT);

            if (!uniqueSkills.add(normalizedSkill)) {

                throw invalidRequest(
                        "Selected skills must not contain duplicates"
                );
            }
        }
    }

    private void validateResponse(
            QuestionGenerationResponse response
    ) {

        log.debug(
                "Initiating question generation AI response validation"
        );

        if (response == null) {

            throw invalidResponse(
                    "Question generation response is empty"
            );
        }

        validateQuestions(
                response.technicalSkillQuestions(),
                "technicalSkillQuestions"
        );

        validateQuestions(
                response.softSkillQuestions(),
                "softSkillQuestions"
        );

        validateQuestions(
                response.behavioralCompetencyQuestions(),
                "behavioralCompetencyQuestions"
        );

        if (response.technicalSkillQuestions().isEmpty()
                && response.softSkillQuestions().isEmpty()
                && response.behavioralCompetencyQuestions().isEmpty()) {

            throw invalidResponse(
                    "AI service did not generate interview questions"
            );
        }

        log.debug(
                "Question generation AI response validated successfully"
        );
    }

    private void validateQuestions(
            List<QuestionGenerationResponse.Question> questions,
            String category
    ) {

        if (questions == null) {

            throw invalidResponse(
                    category + " must not be null"
            );
        }

        for (QuestionGenerationResponse.Question question : questions) {

            if (question == null) {

                throw invalidResponse(
                        category + " contains a null question"
                );
            }

            if (question.question() == null
                    || question.question().isBlank()) {

                throw invalidResponse(
                        category + " contains an invalid question"
                );
            }

            validateRequiredValues(
                    question.skills(),
                    "skills"
            );

            validateRequiredValues(
                    question.keyCriterionChecklist(),
                    "keyCriterionChecklist"
            );
        }

        log.debug(
                "Question category validated successfully. " +
                        "category={}, questionCount={}",
                category,
                questions.size()
        );
    }

    private void validateRequiredValues(
            List<String> values,
            String fieldName
    ) {

        if (values == null || values.isEmpty()) {

            throw invalidResponse(
                    fieldName + " must not be empty"
            );
        }

        if (values.stream().anyMatch(
                value -> value == null || value.isBlank()
        )) {

            throw invalidResponse(
                    fieldName + " contains invalid entries"
            );
        }
    }

    private QuestionGenerationException invalidRequest(
            String message
    ) {

        return new QuestionGenerationException(
                QuestionGenerationException.Code.INVALID_REQUEST,
                message
        );
    }

    private QuestionGenerationException invalidResponse(
            String message
    ) {

        return new QuestionGenerationException(
                QuestionGenerationException.Code.INVALID_RESPONSE,
                message
        );
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}