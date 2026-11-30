package org.welhire.b2c.interview.internal.service;

import org.bson.types.ObjectId;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.client.InterviewAnalysisClient;
import org.welhire.b2c.interview.internal.ai.dto.InterviewAnalysisResponse;
import org.welhire.b2c.interview.internal.ai.dto.JdBasedInterviewAnalysisRequest;
import org.welhire.b2c.interview.internal.ai.dto.RoleBasedInterviewAnalysisRequest;
import org.welhire.b2c.interview.internal.document.InterviewAnswerDocument;
import org.welhire.b2c.interview.internal.document.InterviewEvaluationDocument;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;
import org.welhire.b2c.interview.internal.mapper.InterviewEvaluationMapper;
import org.welhire.b2c.interview.internal.mapper.InterviewEvaluationReportMapper;
import org.welhire.b2c.interview.internal.mapper.InterviewSessionMapper;
import org.welhire.b2c.interview.internal.model.InterviewEvaluationQuestionContext;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewAnswerRepository;
import org.welhire.b2c.interview.internal.repository.InterviewEvaluationRepository;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.web.dto.InterviewEvaluationResponseDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewQuestionReviewResponseDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewSessionResponseDto;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Slf4j
@Service
public class InterviewEvaluationService {

    private final InterviewSessionRepository
            interviewSessionRepository;
    private final InterviewQuestionsRepository
            interviewQuestionsRepository;
    private final InterviewAnswerRepository
            interviewAnswerRepository;
    private final InterviewEvaluationRepository
            interviewEvaluationRepository;
    private final InterviewEvaluationMapper
            interviewEvaluationMapper;
    private final ObjectProvider<InterviewAnalysisClient>
            interviewAnalysisClientProvider;
    private final TransactionTemplate transactionTemplate;
    private final InterviewEvaluationReportMapper
            interviewEvaluationReportMapper;
    private final InterviewSessionMapper
            interviewSessionMapper;

    public InterviewEvaluationService(

            InterviewSessionRepository interviewSessionRepository,

            InterviewQuestionsRepository interviewQuestionsRepository,

            InterviewAnswerRepository interviewAnswerRepository,

            InterviewEvaluationRepository interviewEvaluationRepository,

            InterviewEvaluationMapper interviewEvaluationMapper,

            ObjectProvider<InterviewAnalysisClient>
                    interviewAnalysisClientProvider,

            @Qualifier("transactionManager")
            PlatformTransactionManager transactionManager,

            InterviewEvaluationReportMapper
                    interviewEvaluationReportMapper,

            InterviewSessionMapper interviewSessionMapper
    ) {

        this.interviewSessionRepository =
                interviewSessionRepository;

        this.interviewQuestionsRepository =
                interviewQuestionsRepository;

        this.interviewAnswerRepository =
                interviewAnswerRepository;

        this.interviewEvaluationRepository =
                interviewEvaluationRepository;

        this.interviewEvaluationMapper =
                interviewEvaluationMapper;

        this.interviewAnalysisClientProvider =
                interviewAnalysisClientProvider;

        this.transactionTemplate =
                new TransactionTemplate(transactionManager);

        this.interviewEvaluationReportMapper =
                interviewEvaluationReportMapper;

        this.interviewSessionMapper =
                interviewSessionMapper;
    }

    public InterviewEvaluationDocument evaluateInterview(

            String candidateId,

            String interviewSessionId
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating interview evaluation. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        try {

            validateRequest(
                    candidateId,
                    interviewSessionId
            );

            requireNoActiveTransaction();

            EvaluationPlan plan =
                    inTransaction(
                            () -> prepareEvaluation(
                                    candidateId,
                                    interviewSessionId
                            )
                    );

            if (plan.existingEvaluation() != null) {

                log.info(
                        "Returning existing interview evaluation. " +
                                "candidateId={}, interviewSessionId={}, " +
                                "interviewEvaluationId={}, durationMs={}",
                        candidateId,
                        interviewSessionId,
                        plan.existingEvaluation()
                                .interviewEvaluationId(),
                        elapsedMillis(startTime)
                );

                return plan.existingEvaluation();
            }

            InterviewSession session = plan.session();

            log.info(
                    "Interview evaluation claim committed. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "interviewEvaluationId={}",
                    candidateId,
                    interviewSessionId,
                    session.interviewEvaluationId()
            );

            InterviewAnalysisResponse analysisResponse =
                    invokeAnalysis(plan);

            InterviewEvaluationDocument evaluationDocument =
                    prepareEvaluationDocument(
                            plan,
                            analysisResponse
                    );

            InterviewEvaluationDocument persistedEvaluation =
                    inTransaction(
                            () -> persistEvaluation(
                                    session,
                                    evaluationDocument
                            )
                    );

            log.info(
                    "Interview evaluation completed successfully. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "interviewEvaluationId={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    persistedEvaluation.interviewEvaluationId(),
                    elapsedMillis(startTime)
            );

            return persistedEvaluation;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "Interview evaluation failed. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "errorCode={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (AccessDeniedException exception) {

            log.warn(
                    "Interview evaluation access denied. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "durationMs={}",
                    candidateId,
                    interviewSessionId,
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (DataAccessException exception) {

            log.error(
                    "Interview evaluation database operation failed. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "exceptionType={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw persistenceFailure(
                    "Unable to persist interview evaluation"
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected interview evaluation failure. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "exceptionType={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw persistenceFailure(
                    "Unable to process interview evaluation"
            );
        }
    }

    public InterviewEvaluationResponseDto evaluateInterviewReport(

            String candidateId,

            String interviewSessionId
    ) {

        /*
         * Reuse existing Batch 11C synchronous evaluation flow.
         *
         * This will:
         * - Return an existing evaluation, or
         * - Recover a persisted evaluation, or
         * - Generate and persist a new evaluation.
         */
        evaluateInterview(

                candidateId,

                interviewSessionId
        );

        /*
         * Read the committed session status and construct the
         * candidate-facing report from persisted information.
         */
        InterviewEvaluationResponseDto response =
                getInterviewEvaluation(

                        candidateId,

                        interviewSessionId
                );

        if (response.session().interviewEvaluationStatus()
                != InterviewEvaluationStatus.COMPLETED
                || response.report() == null) {

            throw persistenceFailure(
                    "Completed interview evaluation could not be retrieved"
            );
        }

        return response;
    }

    public InterviewEvaluationResponseDto getInterviewEvaluation(

            String candidateId,

            String interviewSessionId
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating interview evaluation retrieval. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        try {

            validateRequest(

                    candidateId,

                    interviewSessionId
            );

            InterviewSession session =
                    interviewSessionRepository
                            .findByInterviewSessionIdAndCandidateId(

                                    interviewSessionId,

                                    candidateId
                            )
                            .orElseThrow(
                                    () -> new InterviewSessionException(

                                            InterviewSessionException.Code
                                                    .INTERVIEW_SESSION_NOT_FOUND,

                                            "Interview session not found"
                                    )
                            );

            validateEvaluationMetadata(session);

            InterviewEvaluationStatus evaluationStatus =
                    session.interviewEvaluationStatus();

            log.info(
                    "Interview evaluation status retrieved. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "interviewEvaluationStatus={}",
                    candidateId,
                    interviewSessionId,
                    evaluationStatus
            );

            if (evaluationStatus
                    != InterviewEvaluationStatus.NOT_STARTED) {

                if (session.status() != InterviewStatus.COMPLETED) {

                    throw persistenceFailure(
                            "Interview evaluation lifecycle is inconsistent"
                    );
                }

                validateCompletedInterview(session);
            }

            InterviewSessionResponseDto sessionResponse =
                    interviewSessionMapper.toResponseDto(session);

            InterviewEvaluationResponseDto.Report report = null;

            if (evaluationStatus
                    == InterviewEvaluationStatus.COMPLETED) {

                InterviewEvaluationDocument document =
                        findExistingEvaluation(session)
                                .orElseThrow(
                                        () -> persistenceFailure(
                                                "Completed interview evaluation is missing"
                                        )
                                );

                verifyStoredEvaluation(

                        session,

                        document
                );

                log.info(
                        "Persisted interview evaluation retrieved. " +
                                "candidateId={}, interviewSessionId={}, " +
                                "interviewEvaluationId={}",
                        candidateId,
                        interviewSessionId,
                        session.interviewEvaluationId()
                );

                report = buildEvaluationReport(

                        session,

                        document
                );
            }

            InterviewEvaluationResponseDto response =
                    new InterviewEvaluationResponseDto(

                            sessionResponse,

                            report
                    );

            log.info(
                    "Interview evaluation retrieved successfully. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "interviewEvaluationStatus={}, " +
                            "reportAvailable={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    evaluationStatus,
                    report != null,
                    elapsedMillis(startTime)
            );

            return response;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "Interview evaluation retrieval failed. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "errorCode={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (AccessDeniedException exception) {

            log.warn(
                    "Interview evaluation retrieval access denied. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "durationMs={}",
                    candidateId,
                    interviewSessionId,
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (DataAccessException exception) {

            log.error(
                    "Interview evaluation retrieval database failure. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "exceptionType={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw persistenceFailure(
                    "Unable to retrieve interview evaluation"
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected interview evaluation retrieval failure. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "exceptionType={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw persistenceFailure(
                    "Unable to construct interview evaluation response"
            );
        }
    }

    private InterviewEvaluationResponseDto.Report
    buildEvaluationReport(

            InterviewSession session,

            InterviewEvaluationDocument document
    ) {

        List<InterviewEvaluationQuestionContext> answeredQuestions =
                loadAnsweredMainQuestions(session);

        Map<String, InterviewEvaluationDocument.QuestionReview>
                evaluationByQuestionId = new HashMap<>();

        for (var review :
                document.questionByQuestionReview().questions()) {

            if (evaluationByQuestionId.putIfAbsent(

                    review.questionId(),

                    review
            ) != null) {

                throw persistenceFailure(
                        "Duplicate interview question evaluation detected"
                );
            }
        }

        Set<String> answeredQuestionIds =
                answeredQuestions.stream()

                        .map(
                                InterviewEvaluationQuestionContext
                                        ::questionId
                        )

                        .collect(Collectors.toUnmodifiableSet());

        if (!answeredQuestionIds.equals(
                evaluationByQuestionId.keySet()
        )) {

            throw persistenceFailure(
                    "Stored evaluation does not match the interview answers"
            );
        }

        List<InterviewQuestionReviewResponseDto> questionReviews =
                new ArrayList<>();

        for (InterviewEvaluationQuestionContext context :
                answeredQuestions) {

            InterviewEvaluationDocument.QuestionReview review =
                    evaluationByQuestionId.get(
                            context.questionId()
                    );

            InterviewQuestionReviewResponseDto questionReview =
                    interviewEvaluationReportMapper
                            .toQuestionReview(

                                    context,

                                    review
                            );

            questionReviews.add(questionReview);
        }

        var questionByQuestionReview =
                new InterviewEvaluationResponseDto
                        .QuestionByQuestionReview(

                        document.questionByQuestionReview()
                                .totalQuestionsAnalyzed(),

                        List.copyOf(questionReviews)
                );

        InterviewEvaluationResponseDto.Report report =
                interviewEvaluationReportMapper.toReport(

                        document,

                        questionByQuestionReview
                );

        log.info(
                "Interview evaluation report constructed. " +
                        "candidateId={}, interviewSessionId={}, " +
                        "interviewEvaluationId={}, mainQuestions={}",
                session.candidateId(),
                session.interviewSessionId(),
                session.interviewEvaluationId(),
                questionReviews.size()
        );

        return report;
    }

    private EvaluationPlan prepareEvaluation(

            String candidateId,

            String interviewSessionId
    ) {

        InterviewSession session =
                requireLockedSession(
                        candidateId,
                        interviewSessionId
                );

        validateCompletedInterview(session);

        validateEvaluationMetadata(session);

        log.info(
                "Interview evaluation context retrieved. " +
                        "candidateId={}, interviewSessionId={}, " +
                        "interviewType={}, interviewEvaluationStatus={}",
                candidateId,
                interviewSessionId,
                session.interviewType(),
                session.interviewEvaluationStatus()
        );

        Optional<InterviewEvaluationDocument> existingEvaluation =
                findExistingEvaluation(session);

        if (existingEvaluation.isPresent()) {

            InterviewEvaluationDocument document =
                    existingEvaluation.get();

            verifyStoredEvaluation(session, document);

            if (session.interviewEvaluationStatus()
                    == InterviewEvaluationStatus.PROCESSING) {

                markCompleted(session);

                log.info(
                        "Existing evaluation completion recovered. " +
                                "candidateId={}, interviewSessionId={}, " +
                                "interviewEvaluationId={}",
                        candidateId,
                        interviewSessionId,
                        session.interviewEvaluationId()
                );

            } else if (session.interviewEvaluationStatus()
                    != InterviewEvaluationStatus.COMPLETED) {

                throw persistenceFailure(
                        "Inconsistent interview evaluation state"
                );
            }

            return EvaluationPlan.existing(document);
        }

        switch (session.interviewEvaluationStatus()) {

            case COMPLETED -> throw persistenceFailure(
                    "Completed interview evaluation is missing"
            );

            case PROCESSING -> throw evaluationInProgress();

            case NOT_STARTED, FAILED -> {
                // A new or explicitly retried evaluation is permitted.
            }
        }

        Set<String> answeredMainQuestionIds =
                loadAnsweredMainQuestionIds(session);

        log.info(
                "Interview evaluation questions validated. " +
                        "candidateId={}, interviewSessionId={}, " +
                        "answeredMainQuestions={}",
                candidateId,
                interviewSessionId,
                answeredMainQuestionIds.size()
        );

        InterviewAnalysisClient analysisClient =
                interviewAnalysisClientProvider.getIfAvailable();

        if (analysisClient == null) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code
                            .SERVICE_UNAVAILABLE,
                    "Interview analysis service is unavailable"
            );
        }

        Supplier<InterviewAnalysisResponse> analysisAction =
                createAnalysisAction(
                        session,
                        analysisClient
                );

        String interviewEvaluationId = new ObjectId().toHexString();

        int affectedRows =
                interviewSessionRepository
                        .markInterviewEvaluationProcessing(

                                interviewSessionId,

                                candidateId,

                                interviewEvaluationId,

                                Instant.now()
                        );

        requireSingleUpdatedRow(affectedRows);

        InterviewSession claimedSession =
                requireLockedSession(
                        candidateId,
                        interviewSessionId
                );

        validateCompletedInterview(claimedSession);

        validateEvaluationMetadata(claimedSession);

        if (claimedSession.interviewEvaluationStatus()
                != InterviewEvaluationStatus.PROCESSING
                || !interviewEvaluationId.equals(
                claimedSession.interviewEvaluationId()
        )) {

            throw persistenceFailure(
                    "Interview evaluation claim could not be verified"
            );
        }

        return EvaluationPlan.claimed(

                claimedSession,

                answeredMainQuestionIds,

                analysisAction
        );
    }

    private Supplier<InterviewAnalysisResponse>
    createAnalysisAction(

            InterviewSession session,

            InterviewAnalysisClient analysisClient
    ) {

        if (session.cvId() == null
                || session.interviewType() == null) {

            throw persistenceFailure(
                    "Interview analysis context is incomplete"
            );
        }

        return switch (session.interviewType()) {

            case ROLE_BASED -> {

                if (!hasText(session.targetRole())
                        || session.targetRole().length() > 200
                        || session.minExperience() == null
                        || session.maxExperience() == null
                        || session.minExperience() < 0
                        || session.maxExperience()
                        < session.minExperience()) {

                    throw persistenceFailure(
                            "Role based interview context is invalid"
                    );
                }

                var request =
                        new RoleBasedInterviewAnalysisRequest(

                                session.interviewSessionId(),

                                session.cvId(),

                                session.targetRole(),

                                session.minExperience(),

                                session.maxExperience()
                        );

                yield () ->
                        analysisClient.analyzeRoleBased(request);
            }

            case JD_BASED -> {

                if (session.jdId() == null) {

                    throw persistenceFailure(
                            "JD based interview context is invalid"
                    );
                }

                var request =
                        new JdBasedInterviewAnalysisRequest(

                                session.interviewSessionId(),

                                session.cvId(),

                                session.jdId()
                        );

                yield () ->
                        analysisClient.analyzeJdBased(request);
            }
        };
    }

    private InterviewAnalysisResponse invokeAnalysis(
            EvaluationPlan plan
    ) {

        InterviewSession session = plan.session();

        requireNoActiveTransaction();

        log.info(
                "Invoking synchronous AI interview analysis. " +
                        "candidateId={}, interviewSessionId={}, " +
                        "interviewEvaluationId={}, interviewType={}",
                session.candidateId(),
                session.interviewSessionId(),
                session.interviewEvaluationId(),
                session.interviewType()
        );

        try {

            return plan.analysisAction().get();

        } catch (InterviewSessionException exception) {

            if (exception.getCode()
                    == InterviewSessionException.Code.INVALID_REQUEST) {

                /*
                 * The existing analysis client emits INVALID_REQUEST
                 * during request validation, before invoking AI.
                 */
                markFailedSafely(session);

            } else {

                /*
                 * Other analysis client failures may have an
                 * uncertain execution outcome.
                 */
                log.warn(
                        "Interview evaluation outcome is uncertain. " +
                                "candidateId={}, interviewSessionId={}, " +
                                "interviewEvaluationId={}, errorCode={}",
                        session.candidateId(),
                        session.interviewSessionId(),
                        session.interviewEvaluationId(),
                        exception.getCode()
                );
            }

            throw exception;
        }
    }

    private InterviewEvaluationDocument prepareEvaluationDocument(

            EvaluationPlan plan,

            InterviewAnalysisResponse response
    ) {

        InterviewSession session = plan.session();

        try {

            validateEvaluationCoverage(

                    plan.answeredMainQuestionIds(),

                    response
            );

            log.info(
                    "AI interview evaluation coverage validated. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "interviewEvaluationId={}, evaluatedQuestions={}",
                    session.candidateId(),
                    session.interviewSessionId(),
                    session.interviewEvaluationId(),
                    plan.answeredMainQuestionIds().size()
            );

            InterviewEvaluationDocument document =
                    interviewEvaluationMapper.toDocument(

                            session,

                            response,

                            Instant.now()
                    );

            verifyStoredEvaluation(session, document);

            return document;

        } catch (RuntimeException exception) {

            /*
             * AI returned successfully, but local validation or
             * mapping failed. No MongoDB insert was attempted.
             */
            markFailedSafely(session);

            throw exception;
        }
    }

    private InterviewEvaluationDocument persistEvaluation(

            InterviewSession claimedSession,

            InterviewEvaluationDocument document
    ) {

        InterviewSession session =
                requireLockedSession(

                        claimedSession.candidateId(),

                        claimedSession.interviewSessionId()
                );

        validateCompletedInterview(session);

        validateEvaluationMetadata(session);

        requireSameEvaluationClaim(
                claimedSession,
                session
        );

        Optional<InterviewEvaluationDocument> existingEvaluation =
                findExistingEvaluation(session);

        if (existingEvaluation.isPresent()) {

            InterviewEvaluationDocument existingDocument =
                    existingEvaluation.get();

            verifyStoredEvaluation(
                    session,
                    existingDocument
            );

            if (session.interviewEvaluationStatus()
                    == InterviewEvaluationStatus.PROCESSING) {

                markCompleted(session);

            } else if (session.interviewEvaluationStatus()
                    != InterviewEvaluationStatus.COMPLETED) {

                throw persistenceFailure(
                        "Inconsistent interview evaluation state"
                );
            }

            return existingDocument;
        }

        if (session.interviewEvaluationStatus()
                != InterviewEvaluationStatus.PROCESSING) {

            throw persistenceFailure(
                    "Interview evaluation claim is no longer active"
            );
        }

        verifyStoredEvaluation(session, document);

        /*
         * Insert only. Never overwrite an existing evaluation.
         *
         * If this operation fails or has an uncertain outcome,
         * the PostgreSQL claim remains PROCESSING.
         */
        InterviewEvaluationDocument persistedDocument =
                interviewEvaluationRepository.insert(document);

        verifyStoredEvaluation(
                session,
                persistedDocument
        );

        log.info(
                "Interview evaluation document persisted. " +
                        "candidateId={}, interviewSessionId={}, " +
                        "interviewEvaluationId={}",
                session.candidateId(),
                session.interviewSessionId(),
                session.interviewEvaluationId()
        );

        markCompleted(session);

        return persistedDocument;
    }

    private Set<String> loadAnsweredMainQuestionIds(
            InterviewSession session
    ) {

        return loadAnsweredMainQuestions(session)

                .stream()

                .map(
                        InterviewEvaluationQuestionContext::questionId
                )

                .collect(Collectors.toUnmodifiableSet());
    }

    private List<InterviewEvaluationQuestionContext>
    loadAnsweredMainQuestions(
            InterviewSession session
    ) {

        InterviewQuestionsDocument questionsDocument =
                interviewQuestionsRepository
                        .findById(
                                session.interviewSessionId()
                        )
                        .orElseThrow(
                                () -> persistenceFailure(
                                        "Interview questions are missing"
                                )
                        );

        if (!session.interviewSessionId().equals(
                questionsDocument.getInterviewSessionId()
        )
                || !session.candidateId().equals(
                questionsDocument.getCandidateId()
        )
                || session.interviewType()
                != questionsDocument.getInterviewType()
                || !questionsDocument.isQuestionExecutionCompleted()
                || questionsDocument.getCurrentQuestionId() != null) {

            throw persistenceFailure(
                    "Interview question execution state is inconsistent"
            );
        }

        List<InterviewQuestionsDocument.Question> questions =
                questionsDocument.getQuestions();

        if (questions == null || questions.isEmpty()) {

            throw persistenceFailure(
                    "Interview questions are unavailable"
            );
        }

        Map<String, InterviewQuestionsDocument.Question> questionMap =
                new HashMap<>();

        for (var question : questions) {

            if (question == null
                    || question.getQuestionId() == null
                    || !question.getQuestionId().matches("[0-9a-f]{24}")
                    || question.getSequenceNumber() == null
                    || !hasText(question.getQuestion())
                    || questionMap.putIfAbsent(

                    question.getQuestionId(),

                    question
            ) != null) {

                throw persistenceFailure(
                        "Interview question data is invalid"
                );
            }
        }

        List<InterviewAnswerDocument> answers =
                interviewAnswerRepository
                        .findByInterviewSessionIdAndCandidateIdOrderBySequenceNumberAsc(

                                session.interviewSessionId(),

                                session.candidateId()
                        );

        if (answers == null || answers.isEmpty()) {

            throw persistenceFailure(
                    "Completed interview has no persisted answers"
            );
        }

        Set<String> answeredQuestionIds = new HashSet<>();

        List<InterviewEvaluationQuestionContext> answeredQuestions =
                new ArrayList<>();

        for (InterviewAnswerDocument answer : answers) {

            validateMainAnswer(

                    session,

                    answer,

                    questionMap
            );

            if (!answeredQuestionIds.add(
                    answer.getQuestionId()
            )) {

                throw persistenceFailure(
                        "Duplicate main interview answers detected"
                );
            }

            validateFollowUpAnswers(answer);

            InterviewQuestionsDocument.Question question =
                    questionMap.get(
                            answer.getQuestionId()
                    );

            answeredQuestions.add(
                    new InterviewEvaluationQuestionContext(

                            question.getQuestionId(),

                            question.getSequenceNumber(),

                            question.getCategory(),

                            question.getSkills(),

                            question.getQuestion(),

                            answer.getAnswerText(),

                            answer.getSubmittedAt()
                    )
            );
        }

        answeredQuestions.sort(

                Comparator.comparing(
                                InterviewEvaluationQuestionContext::submittedAt
                        )

                        .thenComparingInt(
                                InterviewEvaluationQuestionContext::sequenceNumber
                        )

                        .thenComparing(
                                InterviewEvaluationQuestionContext::questionId
                        )
        );

        return List.copyOf(answeredQuestions);
    }

    private void validateMainAnswer(

            InterviewSession session,

            InterviewAnswerDocument answer,

            Map<String, InterviewQuestionsDocument.Question> questionMap
    ) {

        if (answer == null
                || answer.getQuestionId() == null
                || !answer.getQuestionId().matches("[0-9a-f]{24}")
                || !session.interviewSessionId().equals(
                answer.getInterviewSessionId()
        )
                || !session.candidateId().equals(
                answer.getCandidateId()
        )
                || !hasText(answer.getAnswerText())
                || answer.getSubmittedAt() == null) {

            throw persistenceFailure(
                    "Persisted interview answer is invalid"
            );
        }

        InterviewQuestionsDocument.Question question =
                questionMap.get(answer.getQuestionId());

        if (question == null
                || !Objects.equals(
                question.getSequenceNumber(),
                answer.getSequenceNumber()
        )) {

            throw persistenceFailure(
                    "Interview answer does not match its main question"
            );
        }
    }

    private void validateFollowUpAnswers(
            InterviewAnswerDocument answer
    ) {

        if (answer.getFollowUps() == null) {

            throw persistenceFailure(
                    "Interview follow-up data is unavailable"
            );
        }

        for (InterviewAnswerDocument.FollowUp followUp
                : answer.getFollowUps()) {

            if (followUp == null
                    || !hasText(followUp.getQuestion())
                    || !hasText(followUp.getAnswerText())
                    || followUp.getSubmittedAt() == null) {

                throw persistenceFailure(
                        "Interview contains an incomplete follow-up answer"
                );
            }
        }

        /*
         * Do not reject an old decisionAttemptId on an
         * already completed main question.
         *
         * Batch 7B intentionally retains historical decision
         * claims after AI advances to another main question.
         */
    }

    private void validateEvaluationCoverage(

            Set<String> expectedQuestionIds,

            InterviewAnalysisResponse response
    ) {

        if (response == null
                || response.questionByQuestionReview() == null) {

            throw invalidAnalysisResponse();
        }

        var questionReview =
                response.questionByQuestionReview();

        if (questionReview.questions() == null
                || questionReview.totalQuestionsAnalyzed() == null
                || questionReview.totalQuestionsAnalyzed()
                != expectedQuestionIds.size()
                || questionReview.questions().size()
                != expectedQuestionIds.size()) {

            throw invalidAnalysisResponse();
        }

        Set<String> evaluatedQuestionIds = new HashSet<>();

        for (var question : questionReview.questions()) {

            if (question == null
                    || question.questionId() == null
                    || !question.questionId().matches("[0-9a-f]{24}")
                    || !evaluatedQuestionIds.add(
                    question.questionId()
            )) {

                throw invalidAnalysisResponse();
            }
        }

        if (!expectedQuestionIds.equals(
                evaluatedQuestionIds
        )) {

            throw invalidAnalysisResponse();
        }
    }

    private void verifyStoredEvaluation(

            InterviewSession session,

            InterviewEvaluationDocument document
    ) {

        if (document == null
                || session.interviewEvaluationId() == null
                || !session.interviewEvaluationId().equals(
                document.interviewEvaluationId()
        )
                || !session.interviewSessionId().equals(
                document.interviewSessionId()
        )
                || !session.candidateId().equals(
                document.candidateId()
        )
                || document.createdAt() == null
                || document.interviewPerformance() == null
                || document.summary() == null
                || document.performanceAtAGlance() == null
                || document.hardSkills() == null
                || document.softSkills() == null
                || document.behavioralSkills() == null
                || document.whatsWorking() == null
                || document.whatToImprove() == null
                || document.questionByQuestionReview() == null) {

            throw persistenceFailure(
                    "Stored interview evaluation is inconsistent"
            );
        }

        var review =
                document.questionByQuestionReview();

        if (review.totalQuestionsAnalyzed() == null
                || review.totalQuestionsAnalyzed() <= 0
                || review.questions() == null
                || review.totalQuestionsAnalyzed()
                != review.questions().size()) {

            throw persistenceFailure(
                    "Stored interview question evaluation is invalid"
            );
        }

        Set<String> questionIds = new HashSet<>();

        for (var question : review.questions()) {

            if (question == null
                    || question.questionId() == null
                    || !question.questionId().matches("[0-9a-f]{24}")
                    || !questionIds.add(
                    question.questionId()
            )) {

                throw persistenceFailure(
                        "Stored interview question evaluation is invalid"
                );
            }
        }
    }

    private void markCompleted(
            InterviewSession session
    ) {

        int affectedRows =
                interviewSessionRepository
                        .markInterviewEvaluationCompleted(

                                session.interviewSessionId(),

                                session.candidateId(),

                                session.interviewEvaluationId(),

                                Instant.now()
                        );

        requireSingleUpdatedRow(affectedRows);

        log.info(
                "Interview evaluation completion status updated. " +
                        "candidateId={}, interviewSessionId={}, " +
                        "interviewEvaluationId={}",
                session.candidateId(),
                session.interviewSessionId(),
                session.interviewEvaluationId()
        );
    }

    private void markFailedSafely(
            InterviewSession claimedSession
    ) {

        try {

            inTransaction(() -> {

                InterviewSession session =
                        requireLockedSession(

                                claimedSession.candidateId(),

                                claimedSession.interviewSessionId()
                        );

                validateCompletedInterview(session);

                validateEvaluationMetadata(session);

                requireSameEvaluationClaim(
                        claimedSession,
                        session
                );

                if (session.interviewEvaluationStatus()
                        != InterviewEvaluationStatus.PROCESSING) {

                    throw persistenceFailure(
                            "Interview evaluation claim is no longer active"
                    );
                }

                if (findExistingEvaluation(session).isPresent()) {

                    throw persistenceFailure(
                            "Existing evaluation requires reconciliation"
                    );
                }

                int affectedRows =
                        interviewSessionRepository
                                .markInterviewEvaluationFailed(

                                        session.interviewSessionId(),

                                        session.candidateId(),

                                        session.interviewEvaluationId(),

                                        Instant.now()
                                );

                requireSingleUpdatedRow(affectedRows);

                return Boolean.TRUE;
            });

            log.info(
                    "Interview evaluation marked failed. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "interviewEvaluationId={}",
                    claimedSession.candidateId(),
                    claimedSession.interviewSessionId(),
                    claimedSession.interviewEvaluationId()
            );

        } catch (RuntimeException exception) {

            /*
             * Preserve the original evaluation failure.
             * Do not retry the status update automatically.
             */
            log.error(
                    "Unable to confirm interview evaluation failure status. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "interviewEvaluationId={}, exceptionType={}",
                    claimedSession.candidateId(),
                    claimedSession.interviewSessionId(),
                    claimedSession.interviewEvaluationId(),
                    exception.getClass().getSimpleName()
            );
        }
    }

    private Optional<InterviewEvaluationDocument>
    findExistingEvaluation(
            InterviewSession session
    ) {

        return interviewEvaluationRepository
                .findByInterviewSessionIdAndCandidateId(

                        session.interviewSessionId(),

                        session.candidateId()
                );
    }

    private InterviewSession requireLockedSession(

            String candidateId,

            String interviewSessionId
    ) {

        return interviewSessionRepository
                .findByInterviewSessionIdAndCandidateIdForUpdate(

                        interviewSessionId,

                        candidateId
                )
                .orElseThrow(
                        () -> new InterviewSessionException(
                                InterviewSessionException.Code
                                        .INTERVIEW_SESSION_NOT_FOUND,
                                "Interview session not found"
                        )
                );
    }

    private void validateCompletedInterview(
            InterviewSession session
    ) {

        if (session.status() != InterviewStatus.COMPLETED) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code
                            .INVALID_SESSION_STATUS,
                    "Only completed interviews can be evaluated"
            );
        }

        if (session.startedAt() == null
                || session.completedAt() == null
                || session.completedAt().isBefore(
                session.startedAt()
        )) {

            throw persistenceFailure(
                    "Completed interview lifecycle data is invalid"
            );
        }
    }

    private void validateEvaluationMetadata(
            InterviewSession session
    ) {

        if (session.interviewEvaluationStatus() == null) {

            throw persistenceFailure(
                    "Interview evaluation status is unavailable"
            );
        }

        if (session.interviewEvaluationStatus()
                == InterviewEvaluationStatus.NOT_STARTED) {

            if (session.interviewEvaluationId() != null
                    || session.interviewEvaluationUpdatedAt() != null) {

                throw persistenceFailure(
                        "Interview evaluation metadata is inconsistent"
                );
            }

        } else if (session.interviewEvaluationId() == null
                || session.interviewEvaluationUpdatedAt() == null) {

            throw persistenceFailure(
                    "Interview evaluation metadata is incomplete"
            );
        }
    }

    private void requireSameEvaluationClaim(

            InterviewSession claimedSession,

            InterviewSession currentSession
    ) {

        if (claimedSession.interviewEvaluationId() == null
                || !claimedSession.interviewEvaluationId().equals(
                currentSession.interviewEvaluationId()
        )) {

            throw persistenceFailure(
                    "Interview evaluation claim has changed"
            );
        }
    }

    private void validateRequest(

            String candidateId,

            String interviewSessionId
    ) {

        if (candidateId == null || !candidateId.matches("[0-9a-f]{24}")) {

            throw new AccessDeniedException(
                    "Candidate identity is required"
            );
        }

        if (interviewSessionId == null || !interviewSessionId.matches("[0-9a-f]{24}")) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.INVALID_REQUEST,
                    "Interview session ID is required"
            );
        }
    }

    private void requireNoActiveTransaction() {

        if (TransactionSynchronizationManager
                .isActualTransactionActive()) {

            throw persistenceFailure(
                    "Interview evaluation requires independent transactions"
            );
        }
    }

    private <T> T inTransaction(
            Supplier<T> operation
    ) {

        T result =
                transactionTemplate.execute(
                        status -> operation.get()
                );

        if (result == null) {

            throw persistenceFailure(
                    "Interview evaluation transaction returned no result"
            );
        }

        return result;
    }

    private void requireSingleUpdatedRow(
            int affectedRows
    ) {

        if (affectedRows != 1) {

            throw persistenceFailure(
                    "Interview evaluation status update failed"
            );
        }
    }

    private boolean hasText(String value) {

        return value != null && !value.isBlank();
    }

    private InterviewSessionException
    evaluationInProgress() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .INTERVIEW_EVALUATION_IN_PROGRESS,
                "Interview evaluation is already in progress"
        );
    }

    private InterviewSessionException
    invalidAnalysisResponse() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .INTERVIEW_ANALYSIS_REQUEST_FAILED,
                "AI evaluation does not match the answered interview questions"
        );
    }

    private InterviewSessionException persistenceFailure(
            String message
    ) {

        return new InterviewSessionException(
                InterviewSessionException.Code.PERSISTENCE_FAILED,
                message
        );
    }

    private long elapsedMillis(
            long startTime
    ) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }

    private record EvaluationPlan(

            InterviewSession session,

            Set<String> answeredMainQuestionIds,

            Supplier<InterviewAnalysisResponse> analysisAction,

            InterviewEvaluationDocument existingEvaluation

    ) {

        private static EvaluationPlan existing(
                InterviewEvaluationDocument document
        ) {

            return new EvaluationPlan(

                    null,

                    Set.of(),

                    null,

                    document
            );
        }

        private static EvaluationPlan claimed(

                InterviewSession session,

                Set<String> answeredMainQuestionIds,

                Supplier<InterviewAnalysisResponse> analysisAction
        ) {

            return new EvaluationPlan(

                    session,

                    Set.copyOf(answeredMainQuestionIds),

                    analysisAction,

                    null
            );
        }
    }
}