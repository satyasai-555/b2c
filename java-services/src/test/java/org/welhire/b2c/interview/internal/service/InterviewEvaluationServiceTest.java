package org.welhire.b2c.interview.internal.service;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.QuestionCategory;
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
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewAnswerRepository;
import org.welhire.b2c.interview.internal.repository.InterviewEvaluationRepository;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.web.dto.InterviewEvaluationResponseDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewQuestionReviewResponseDto;

import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewEvaluationServiceTest {

    private static final String SESSION_ID =
            new ObjectId().toHexString();

    private static final String CANDIDATE_ID =
            new ObjectId().toHexString();

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final String JD_ID =
            new ObjectId().toHexString();

    private static final String EVALUATION_ID =
            new ObjectId().toHexString();

    private static final String FIRST_QUESTION_ID =
            new ObjectId().toHexString();

    private static final String SECOND_QUESTION_ID =
            new ObjectId().toHexString();

    private static final String THIRD_QUESTION_ID =
            new ObjectId().toHexString();

    private static final Instant NOW =
            Instant.parse("2026-11-28T10:00:00Z");

    @Mock
    private InterviewSessionRepository
            interviewSessionRepository;

    @Mock
    private InterviewQuestionsRepository
            interviewQuestionsRepository;

    @Mock
    private InterviewAnswerRepository
            interviewAnswerRepository;

    @Mock
    private InterviewEvaluationRepository
            interviewEvaluationRepository;

    @Mock
    private InterviewAnalysisClient
            interviewAnalysisClient;

    @Mock
    private ObjectProvider<InterviewAnalysisClient>
            interviewAnalysisClientProvider;

    @Mock
    private PlatformTransactionManager
            transactionManager;

    private final InterviewEvaluationMapper
            interviewEvaluationMapper =
            Mappers.getMapper(
                    InterviewEvaluationMapper.class
            );

    private final AtomicReference<InterviewSession>
            currentSession =
            new AtomicReference<>();

    private InterviewEvaluationService
            interviewEvaluationService;

    private final InterviewEvaluationReportMapper
            interviewEvaluationReportMapper =
            Mappers.getMapper(
                    InterviewEvaluationReportMapper.class
            );

    private final InterviewSessionMapper
            interviewSessionMapper =
            Mappers.getMapper(
                    InterviewSessionMapper.class
            );

    @BeforeEach
    void setUp() {

        lenient().when(
                transactionManager.getTransaction(
                        any(TransactionDefinition.class)
                )
        ).thenAnswer(
                invocation -> new SimpleTransactionStatus()
        );

        interviewEvaluationService =
                new InterviewEvaluationService(

                        interviewSessionRepository,

                        interviewQuestionsRepository,

                        interviewAnswerRepository,

                        interviewEvaluationRepository,

                        interviewEvaluationMapper,

                        interviewAnalysisClientProvider,

                        transactionManager,

                        interviewEvaluationReportMapper,

                        interviewSessionMapper
                );
    }

    @Test
    void shouldEvaluateRoleBasedInterview() {

        stubNewEvaluation(
                InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED
        );

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenReturn(validAnalysisResponse());

        stubSuccessfulPersistence();

        InterviewEvaluationDocument result =
                evaluate();

        String evaluationId =
                currentSession.get()
                        .interviewEvaluationId();

        assertEquals(
                evaluationId,
                result.interviewEvaluationId()
        );

        assertEquals(
                SESSION_ID,
                result.interviewSessionId()
        );

        assertEquals(
                CANDIDATE_ID,
                result.candidateId()
        );

        assertEquals(
                65,
                result.interviewPerformance()
                        .overallScore()
        );

        /*
         * Three main questions were generated.
         * Only two main questions were answered.
         * The first main question has two follow-ups.
         */
        assertEquals(
                2,
                result.questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        assertEquals(
                List.of(
                        FIRST_QUESTION_ID,
                        SECOND_QUESTION_ID
                ),
                result.questionByQuestionReview()
                        .questions()
                        .stream()
                        .map(
                                InterviewEvaluationDocument
                                        .QuestionReview::questionId
                        )
                        .toList()
        );

        InOrder order =
                inOrder(

                        interviewSessionRepository,

                        transactionManager,

                        interviewAnalysisClient,

                        interviewEvaluationRepository
                );

        order.verify(interviewSessionRepository)
                .markInterviewEvaluationProcessing(

                        eq(SESSION_ID),

                        eq(CANDIDATE_ID),

                        eq(evaluationId),

                        any(Instant.class)
                );

        order.verify(transactionManager)
                .commit(any());

        order.verify(interviewAnalysisClient)
                .analyzeRoleBased(
                        createRoleBasedRequest()
                );

        order.verify(transactionManager)
                .getTransaction(
                        any(TransactionDefinition.class)
                );

        order.verify(interviewEvaluationRepository)
                .insert(any(InterviewEvaluationDocument.class));

        order.verify(interviewSessionRepository)
                .markInterviewEvaluationCompleted(

                        eq(SESSION_ID),

                        eq(CANDIDATE_ID),

                        eq(evaluationId),

                        any(Instant.class)
                );

        order.verify(transactionManager)
                .commit(any());

        verify(interviewAnalysisClient, never())
                .analyzeJdBased(any());
    }

    @Test
    void shouldEvaluateJdBasedInterview() {

        stubNewEvaluation(
                InterviewType.JD_BASED,
                InterviewEvaluationStatus.NOT_STARTED
        );

        var request =
                new JdBasedInterviewAnalysisRequest(

                        SESSION_ID,

                        CV_ID,

                        JD_ID
                );

        when(
                interviewAnalysisClient.analyzeJdBased(
                        request
                )
        ).thenReturn(validAnalysisResponse());

        stubSuccessfulPersistence();

        var result = evaluate();

        assertNotNull(
                result.interviewEvaluationId()
        );

        assertEquals(
                2,
                result.questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        verify(interviewAnalysisClient)
                .analyzeJdBased(request);

        verify(interviewAnalysisClient, never())
                .analyzeRoleBased(any());

        verify(interviewEvaluationRepository)
                .insert(any(InterviewEvaluationDocument.class));
    }

    @Test
    void shouldReturnExistingCompletedEvaluation() {

        InterviewSession session =
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.COMPLETED,

                        InterviewEvaluationStatus.COMPLETED,

                        EVALUATION_ID
                );

        stubSession(session);

        InterviewEvaluationDocument document =
                createStoredEvaluation(session);

        stubStoredEvaluation(document);

        var result = evaluate();

        assertSame(
                document,
                result
        );

        verifyNoInteractions(

                interviewAnalysisClientProvider,

                interviewAnalysisClient,

                interviewQuestionsRepository,

                interviewAnswerRepository
        );

        verify(interviewEvaluationRepository, never())
                .insert(any(InterviewEvaluationDocument.class));

        verify(interviewSessionRepository, never())
                .markInterviewEvaluationProcessing(

                        any(),

                        any(),

                        any(),

                        any()
                );
    }

    @Test
    void shouldRejectDuplicateEvaluationWhileProcessing() {

        stubSession(
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.COMPLETED,

                        InterviewEvaluationStatus.PROCESSING,

                        EVALUATION_ID
                )
        );

        stubNoStoredEvaluation();

        assertFailure(
                InterviewSessionException.Code
                        .INTERVIEW_EVALUATION_IN_PROGRESS
        );

        verifyNoInteractions(

                interviewAnalysisClientProvider,

                interviewAnalysisClient,

                interviewQuestionsRepository,

                interviewAnswerRepository
        );

        verify(interviewEvaluationRepository, never())
                .insert(any(InterviewEvaluationDocument.class));
    }

    @Test
    void shouldRecoverEvaluationAlreadyPersistedInMongoDb() {

        InterviewSession session =
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.COMPLETED,

                        InterviewEvaluationStatus.PROCESSING,

                        EVALUATION_ID
                );

        stubSession(session);

        InterviewEvaluationDocument document =
                createStoredEvaluation(session);

        stubStoredEvaluation(document);

        when(
                interviewSessionRepository
                        .markInterviewEvaluationCompleted(

                                eq(SESSION_ID),

                                eq(CANDIDATE_ID),

                                eq(EVALUATION_ID),

                                any(Instant.class)
                        )
        ).thenReturn(1);

        var result = evaluate();

        assertSame(
                document,
                result
        );

        verify(interviewSessionRepository)
                .markInterviewEvaluationCompleted(

                        eq(SESSION_ID),

                        eq(CANDIDATE_ID),

                        eq(EVALUATION_ID),

                        any(Instant.class)
                );

        verifyNoInteractions(

                interviewAnalysisClientProvider,

                interviewAnalysisClient
        );

        verify(interviewEvaluationRepository, never())
                .insert(any(InterviewEvaluationDocument.class));
    }

    @Test
    void shouldRejectInterviewNotOwnedByCandidate() {

        when(
                interviewSessionRepository
                        .findByInterviewSessionIdAndCandidateIdForUpdate(

                                SESSION_ID,

                                CANDIDATE_ID
                        )
        ).thenReturn(Optional.empty());

        assertFailure(
                InterviewSessionException.Code
                        .INTERVIEW_SESSION_NOT_FOUND
        );

        verifyNoInteractions(

                interviewQuestionsRepository,

                interviewAnswerRepository,

                interviewEvaluationRepository,

                interviewAnalysisClientProvider,

                interviewAnalysisClient
        );
    }

    @Test
    void shouldRejectTerminatedInterview() {

        stubSession(
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.TERMINATED,

                        InterviewEvaluationStatus.NOT_STARTED,

                        null
                )
        );

        assertFailure(
                InterviewSessionException.Code
                        .INVALID_SESSION_STATUS
        );

        verifyNoInteractions(

                interviewEvaluationRepository,

                interviewAnalysisClientProvider,

                interviewAnalysisClient
        );
    }

    @Test
    void shouldRejectInterviewWithIncompleteFollowUp() {

        stubSession(
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.COMPLETED,

                        InterviewEvaluationStatus.NOT_STARTED,

                        null
                )
        );

        stubNoStoredEvaluation();

        stubQuestionContext(
                InterviewType.ROLE_BASED,
                false
        );

        assertFailure(
                InterviewSessionException.Code
                        .PERSISTENCE_FAILED
        );

        verifyNoInteractions(

                interviewAnalysisClientProvider,

                interviewAnalysisClient
        );

        verify(interviewSessionRepository, never())
                .markInterviewEvaluationProcessing(

                        any(),

                        any(),

                        any(),

                        any()
                );
    }

    @Test
    void shouldRejectWhenAnalysisClientIsUnavailable() {

        stubSession(
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.COMPLETED,

                        InterviewEvaluationStatus.NOT_STARTED,

                        null
                )
        );

        stubNoStoredEvaluation();

        stubQuestionContext(
                InterviewType.ROLE_BASED,
                true
        );

        when(
                interviewAnalysisClientProvider.getIfAvailable()
        ).thenReturn(null);

        assertFailure(
                InterviewSessionException.Code
                        .SERVICE_UNAVAILABLE
        );

        verify(interviewSessionRepository, never())
                .markInterviewEvaluationProcessing(

                        any(),

                        any(),

                        any(),

                        any()
                );

        verifyNoInteractions(interviewAnalysisClient);
    }

    @Test
    void shouldRejectUnexpectedEvaluatedQuestionId() {

        stubNewEvaluation(
                InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED
        );

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenReturn(
                createAnalysisResponse(

                        FIRST_QUESTION_ID,

                        THIRD_QUESTION_ID
                )
        );

        when(
                interviewSessionRepository
                        .markInterviewEvaluationFailed(

                                eq(SESSION_ID),

                                eq(CANDIDATE_ID),

                                any(String.class),

                                any(Instant.class)
                        )
        ).thenReturn(1);

        assertFailure(
                InterviewSessionException.Code
                        .INTERVIEW_ANALYSIS_REQUEST_FAILED
        );

        verify(interviewSessionRepository)
                .markInterviewEvaluationFailed(

                        eq(SESSION_ID),

                        eq(CANDIDATE_ID),

                        eq(
                                currentSession.get()
                                        .interviewEvaluationId()
                        ),

                        any(Instant.class)
                );

        verify(interviewEvaluationRepository, never())
                .insert(any(InterviewEvaluationDocument.class));

        verifyNoCompletionUpdate();
    }

    @Test
    void shouldPreserveProcessingClaimOnUncertainAiFailure() {

        stubNewEvaluation(
                InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED
        );

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenThrow(
                new InterviewSessionException(

                        InterviewSessionException.Code
                                .SERVICE_UNAVAILABLE,

                        "AI interview analysis service is unavailable"
                )
        );

        assertFailure(
                InterviewSessionException.Code
                        .SERVICE_UNAVAILABLE
        );

        verify(interviewAnalysisClient, times(1))
                .analyzeRoleBased(
                        createRoleBasedRequest()
                );

        verifyNoFailureUpdate();

        verifyNoCompletionUpdate();

        verify(interviewEvaluationRepository, never())
                .insert(any(InterviewEvaluationDocument.class));
    }

    @Test
    void shouldPreserveProcessingClaimOnMongoInsertFailure() {

        stubNewEvaluation(
                InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED
        );

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenReturn(validAnalysisResponse());

        when(
                interviewEvaluationRepository.insert(
                        any(InterviewEvaluationDocument.class)
                )
        ).thenThrow(
                new DataAccessResourceFailureException(
                        "MongoDB insert outcome unavailable"
                )
        );

        assertFailure(
                InterviewSessionException.Code
                        .PERSISTENCE_FAILED
        );

        verify(interviewEvaluationRepository)
                .insert(any(InterviewEvaluationDocument.class));

        verifyNoCompletionUpdate();

        verifyNoFailureUpdate();

        verify(transactionManager)
                .rollback(any());
    }

    @Test
    void shouldNotMarkFailedAfterMongoInsertSucceeds() {

        stubNewEvaluation(
                InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED
        );

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenReturn(
                validAnalysisResponse()
        );

        when(
                interviewEvaluationRepository.insert(
                        any(InterviewEvaluationDocument.class)
                )
        ).thenAnswer(
                invocation -> invocation.getArgument(0)
        );

        when(
                interviewSessionRepository
                        .markInterviewEvaluationCompleted(

                                eq(SESSION_ID),

                                eq(CANDIDATE_ID),

                                any(String.class),

                                any(Instant.class)
                        )
        ).thenReturn(0);

        InterviewSessionException exception =
                assertThrows(

                        InterviewSessionException.class,

                        this::evaluate
                );

        String diagnostics =
                "Session repository calls: "
                        + invokedMethods(interviewSessionRepository)
                        + "; AI client calls: "
                        + invokedMethods(interviewAnalysisClient)
                        + "; Evaluation repository calls: "
                        + invokedMethods(interviewEvaluationRepository);

        assertEquals(
                InterviewSessionException.Code.PERSISTENCE_FAILED,
                exception.getCode(),
                diagnostics
        );

        assertEquals(
                "Interview evaluation status update failed",
                exception.getMessage(),
                "Evaluation failed at an unexpected stage. " + diagnostics
        );

        assertTrue(
                mockingDetails(interviewEvaluationRepository)
                        .getInvocations()
                        .stream()
                        .anyMatch(invocation ->
                                "insert".equals(
                                        invocation.getMethod().getName()
                                )
                        ),
                "MongoDB insertion was not reached. " + diagnostics
        );

        String interviewEvaluationId =
                currentSession.get()
                        .interviewEvaluationId();

        assertNotNull(interviewEvaluationId);

        InOrder order =
                inOrder(

                        interviewAnalysisClient,

                        interviewEvaluationRepository,

                        interviewSessionRepository
                );

        order.verify(interviewAnalysisClient)
                .analyzeRoleBased(
                        createRoleBasedRequest()
                );

        order.verify(interviewEvaluationRepository)
                .insert(
                        any(InterviewEvaluationDocument.class)
                );

        order.verify(interviewSessionRepository)
                .markInterviewEvaluationCompleted(

                        eq(SESSION_ID),

                        eq(CANDIDATE_ID),

                        eq(interviewEvaluationId),

                        any(Instant.class)
                );

        verifyNoFailureUpdate();

        verify(transactionManager)
                .rollback(any());
    }

    @Test
    void shouldCreateNewEvaluationIdForExplicitFailedRetry() {

        stubNewEvaluation(
                InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.FAILED
        );

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenReturn(validAnalysisResponse());

        stubSuccessfulPersistence();

        var result = evaluate();

        assertNotEquals(
                EVALUATION_ID,
                result.interviewEvaluationId()
        );

        assertEquals(
                currentSession.get()
                        .interviewEvaluationId(),
                result.interviewEvaluationId()
        );
    }

    @Test
    void shouldRejectStaleEvaluationClaimBeforePersistence() {

        stubNewEvaluation(
                InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED
        );

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenAnswer(invocation -> {

            currentSession.set(
                    createSession(

                            InterviewType.ROLE_BASED,

                            InterviewStatus.COMPLETED,

                            InterviewEvaluationStatus.PROCESSING,

                            new ObjectId().toHexString()
                    )
            );

            return validAnalysisResponse();
        });

        assertFailure(
                InterviewSessionException.Code
                        .PERSISTENCE_FAILED
        );

        verify(interviewEvaluationRepository, never())
                .insert(any(InterviewEvaluationDocument.class));

        verifyNoCompletionUpdate();

        verifyNoFailureUpdate();
    }

    private List<String> invokedMethods(Object mock) {

        return mockingDetails(mock)
                .getInvocations()
                .stream()
                .map(invocation -> invocation.getMethod().getName())
                .toList();
    }

    private InterviewEvaluationDocument evaluate() {

        return interviewEvaluationService.evaluateInterview(

                CANDIDATE_ID,

                SESSION_ID
        );
    }

    private void assertFailure(
            InterviewSessionException.Code expectedCode
    ) {

        InterviewSessionException exception =
                assertThrows(

                        InterviewSessionException.class,

                        this::evaluate
                );

        assertEquals(
                expectedCode,
                exception.getCode()
        );
    }

    private void stubNewEvaluation(

            InterviewType interviewType,

            InterviewEvaluationStatus evaluationStatus
    ) {

        String existingEvaluationId =
                evaluationStatus == InterviewEvaluationStatus.FAILED
                        ? EVALUATION_ID
                        : null;

        stubSession(
                createSession(

                        interviewType,

                        InterviewStatus.COMPLETED,

                        evaluationStatus,

                        existingEvaluationId
                )
        );

        stubNoStoredEvaluation();

        stubQuestionContext(
                interviewType,
                true
        );

        when(
                interviewAnalysisClientProvider.getIfAvailable()
        ).thenReturn(interviewAnalysisClient);

        when(
                interviewSessionRepository
                        .markInterviewEvaluationProcessing(

                                eq(SESSION_ID),

                                eq(CANDIDATE_ID),

                                any(String.class),

                                any(Instant.class)
                        )
        ).thenAnswer(invocation -> {

            String newEvaluationId =
                    invocation.getArgument(2);

            currentSession.set(
                    createSession(

                            interviewType,

                            InterviewStatus.COMPLETED,

                            InterviewEvaluationStatus.PROCESSING,

                            newEvaluationId
                    )
            );

            return 1;
        });
    }

    private void stubSession(
            InterviewSession session
    ) {

        currentSession.set(session);

        when(
                interviewSessionRepository
                        .findByInterviewSessionIdAndCandidateIdForUpdate(

                                SESSION_ID,

                                CANDIDATE_ID
                        )
        ).thenAnswer(
                invocation ->
                        Optional.of(currentSession.get())
        );
    }

    private void stubSuccessfulPersistence() {

        when(
                interviewEvaluationRepository.insert(
                        any(InterviewEvaluationDocument.class)
                )
        ).thenAnswer(
                invocation -> invocation.getArgument(0)
        );

        when(
                interviewSessionRepository
                        .markInterviewEvaluationCompleted(

                                eq(SESSION_ID),

                                eq(CANDIDATE_ID),

                                any(String.class),

                                any(Instant.class)
                        )
        ).thenReturn(1);
    }

    private void stubNoStoredEvaluation() {

        when(
                interviewEvaluationRepository
                        .findByInterviewSessionIdAndCandidateId(

                                SESSION_ID,

                                CANDIDATE_ID
                        )
        ).thenReturn(Optional.empty());
    }

    private void stubStoredEvaluation(
            InterviewEvaluationDocument document
    ) {

        when(
                interviewEvaluationRepository
                        .findByInterviewSessionIdAndCandidateId(

                                SESSION_ID,

                                CANDIDATE_ID
                        )
        ).thenReturn(
                Optional.of(document)
        );
    }

    private void verifyNoFailureUpdate() {

        verify(interviewSessionRepository, never())
                .markInterviewEvaluationFailed(

                        any(),

                        any(),

                        any(),

                        any()
                );
    }

    private void verifyNoCompletionUpdate() {

        verify(interviewSessionRepository, never())
                .markInterviewEvaluationCompleted(

                        any(),

                        any(),

                        any(),

                        any()
                );
    }

    private InterviewQuestionsDocument stubQuestions(InterviewType interviewType) {

        InterviewQuestionsDocument document =
                new InterviewQuestionsDocument();

        document.setInterviewSessionId(SESSION_ID);

        document.setCandidateId(CANDIDATE_ID);

        document.setInterviewType(interviewType);

        document.setQuestionExecutionCompleted(true);

        document.setCurrentQuestionId(null);

        document.setCreatedAt(
                NOW.minusSeconds(1200)
        );

        document.setVersion(0L);

        document.setQuestions(
                List.of(

                        createQuestion(

                                FIRST_QUESTION_ID,

                                1,

                                QuestionCategory.TECHNICAL_SKILL,

                                "Explain dependency injection."
                        ),

                        createQuestion(

                                SECOND_QUESTION_ID,

                                2,

                                QuestionCategory.SOFT_SKILL,

                                "Explain your communication approach."
                        ),

                        createQuestion(

                                THIRD_QUESTION_ID,

                                3,

                                QuestionCategory.BEHAVIORAL_COMPETENCY,

                                "Describe an example of ownership."
                        )
                )
        );

        when(
                interviewQuestionsRepository.findById(
                        SESSION_ID
                )
        ).thenReturn(
                Optional.of(document)
        );

        return document;
    }

    private InterviewAnswerDocument stubQuestionContext(
            InterviewType interviewType, boolean completeFollowUps
    ) {

        stubQuestions(interviewType);

        InterviewAnswerDocument firstAnswer =
                createAnswer(
                        FIRST_QUESTION_ID,
                        1
                );

        firstAnswer.getFollowUps().add(
                createFollowUp(true)
        );

        firstAnswer.getFollowUps().add(
                createFollowUp(completeFollowUps)
        );

        /*
         * Historical AI decision claim must not block
         * evaluation of a completed main question.
         */
        firstAnswer.setDecisionAttemptId(
                UUID.randomUUID()
        );

        InterviewAnswerDocument secondAnswer =
                createAnswer(
                        SECOND_QUESTION_ID,
                        2
                );

        when(
                interviewAnswerRepository
                        .findByInterviewSessionIdAndCandidateIdOrderBySequenceNumberAsc(

                                SESSION_ID,

                                CANDIDATE_ID
                        )
        ).thenReturn(
                List.of(
                        firstAnswer,
                        secondAnswer
                )
        );

        return firstAnswer;
    }

    private InterviewQuestionsDocument.Question createQuestion(

            String questionId,

            int sequenceNumber,

            QuestionCategory category,

            String questionText
    ) {

        var question =
                new InterviewQuestionsDocument.Question();

        question.setQuestionId(questionId);

        question.setSequenceNumber(sequenceNumber);

        question.setCategory(category);

        question.setQuestion(questionText);

        question.setSkills(
                List.of("Java")
        );

        question.setKeyCriterionChecklist(
                List.of("Conceptual understanding")
        );

        return question;
    }

    private InterviewAnswerDocument createAnswer(

            String questionId,

            int sequenceNumber
    ) {

        var answer =
                new InterviewAnswerDocument();

        answer.setQuestionId(questionId);

        answer.setInterviewSessionId(SESSION_ID);

        answer.setCandidateId(CANDIDATE_ID);

        answer.setSequenceNumber(sequenceNumber);

        answer.setAnswerText(
                "Candidate main answer."
        );

        answer.setSubmittedAt(
                NOW.minusSeconds(300 - sequenceNumber)
        );

        answer.setVersion(0L);

        return answer;
    }

    private InterviewAnswerDocument.FollowUp createFollowUp(
            boolean answered
    ) {

        var followUp =
                new InterviewAnswerDocument.FollowUp();

        followUp.setQuestion(
                "Can you provide a practical example?"
        );

        followUp.setGeneratedAt(
                NOW.minusSeconds(290)
        );

        if (answered) {

            followUp.setAnswerText(
                    "Candidate follow-up answer."
            );

            followUp.setSubmittedAt(
                    NOW.minusSeconds(280)
            );
        }

        return followUp;
    }

    private InterviewSession createSession(

            InterviewType interviewType,

            InterviewStatus interviewStatus,

            InterviewEvaluationStatus evaluationStatus,

            String evaluationId
    ) {

        boolean roleBased =
                interviewType == InterviewType.ROLE_BASED;

        return new InterviewSession(

                SESSION_ID,

                CANDIDATE_ID,

                CV_ID,

                roleBased ? null : JD_ID,

                interviewType,

                roleBased ? "Java Developer" : null,

                roleBased ? 3 : null,

                roleBased ? 5 : null,

                List.of("Java", "Spring Boot"),

                interviewStatus,

                3,

                NOW.minusSeconds(1500),

                NOW,

                NOW.minusSeconds(1200),

                interviewStatus == InterviewStatus.COMPLETED
                        ? NOW.minusSeconds(30)
                        : null,

                interviewStatus == InterviewStatus.TERMINATED
                        ? NOW.minusSeconds(30)
                        : null,

                null,

                null,

                null,

                null,

                evaluationId,

                evaluationStatus,

                evaluationId == null
                        ? null
                        : NOW
        );
    }

    private RoleBasedInterviewAnalysisRequest
    createRoleBasedRequest() {

        return new RoleBasedInterviewAnalysisRequest(

                SESSION_ID,

                CV_ID,

                "Java Developer",

                3,

                5
        );
    }

    private InterviewEvaluationDocument createStoredEvaluation(
            InterviewSession session
    ) {

        return interviewEvaluationMapper.toDocument(

                session,

                validAnalysisResponse(),

                NOW
        );
    }

    private InterviewAnalysisResponse validAnalysisResponse() {

        return createAnalysisResponse(

                FIRST_QUESTION_ID,

                SECOND_QUESTION_ID
        );
    }

    private InterviewAnalysisResponse createAnalysisResponse(
            String... questionIds
    ) {

        List<InterviewAnalysisResponse.QuestionReview> reviews =
                Arrays.stream(questionIds)

                        .map(questionId ->
                                new InterviewAnalysisResponse
                                        .QuestionReview(

                                        questionId,

                                        70,

                                        "Illustrative ideal answer.",

                                        List.of(
                                                "Conceptual understanding"
                                        ),

                                        "Illustrative common mistake.",

                                        List.of(
                                                "Practical application"
                                        )
                                )
                        )
                        .toList();

        return new InterviewAnalysisResponse(

                new InterviewAnalysisResponse
                        .InterviewPerformance(

                        65,

                        "Average"
                ),

                new InterviewAnalysisResponse
                        .Summary(
                        "Good foundational knowledge."
                ),

                new InterviewAnalysisResponse
                        .PerformanceAtAGlance(

                        new InterviewAnalysisResponse
                                .PerformanceScore(65),

                        new InterviewAnalysisResponse
                                .PerformanceScore(70)
                ),

                new InterviewAnalysisResponse
                        .SkillAnalysis(

                        90,

                        List.of(
                                new InterviewAnalysisResponse.Skill(

                                        "Java",

                                        95,

                                        "Expert"
                                )
                        )
                ),

                new InterviewAnalysisResponse
                        .SkillAnalysis(

                        80,

                        List.of()
                ),

                new InterviewAnalysisResponse
                        .SkillAnalysis(

                        85,

                        List.of()
                ),

                List.of(
                        new InterviewAnalysisResponse.Feedback(

                                "Technical knowledge",

                                "Understands foundational concepts."
                        )
                ),

                List.of(
                        new InterviewAnalysisResponse.Feedback(

                                "Practical examples",

                                "Provide more implementation examples."
                        )
                ),

                new InterviewAnalysisResponse
                        .QuestionByQuestionReview(

                        reviews.size(),

                        reviews
                )
        );
    }

    @ParameterizedTest
    @EnumSource(
            value = InterviewEvaluationStatus.class,
            names = {
                    "NOT_STARTED",
                    "PROCESSING",
                    "FAILED"
            }
    )
    void shouldReturnEvaluationStatusWithoutReport(
            InterviewEvaluationStatus evaluationStatus
    ) {

        InterviewSession session =
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.COMPLETED,

                        evaluationStatus,

                        evaluationStatus
                                == InterviewEvaluationStatus.NOT_STARTED
                                ? null
                                : EVALUATION_ID
                );

        stubReadableSession(session);

        InterviewEvaluationResponseDto response =
                retrieveEvaluation();

        assertEquals(
                SESSION_ID,
                response.session().interviewSessionId()
        );

        assertEquals(
                evaluationStatus,
                response.session().interviewEvaluationStatus()
        );

        assertNull(response.report());

        verifyNoInteractions(

                interviewEvaluationRepository,

                interviewQuestionsRepository,

                interviewAnswerRepository,

                interviewAnalysisClientProvider,

                interviewAnalysisClient,

                transactionManager
        );
    }

    @Test
    void shouldReturnNotStartedEvaluationForActiveInterview() {

        InterviewSession session =
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.IN_PROGRESS,

                        InterviewEvaluationStatus.NOT_STARTED,

                        null
                );

        stubReadableSession(session);

        var response = retrieveEvaluation();

        assertEquals(
                InterviewStatus.IN_PROGRESS,
                response.session().status()
        );

        assertEquals(
                InterviewEvaluationStatus.NOT_STARTED,
                response.session().interviewEvaluationStatus()
        );

        assertNull(response.report());

        verifyNoInteractions(

                interviewEvaluationRepository,

                interviewQuestionsRepository,

                interviewAnswerRepository,

                interviewAnalysisClientProvider,

                interviewAnalysisClient,

                transactionManager
        );
    }

    @Test
    void shouldRetrieveCompletedEvaluationReport() {

        InterviewSession session =
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.COMPLETED,

                        InterviewEvaluationStatus.COMPLETED,

                        EVALUATION_ID
                );

        stubReadableSession(session);

        stubQuestionContext(

                InterviewType.ROLE_BASED,

                true
        );

        /*
         * AI evaluation order intentionally differs
         * from the main answer submission order.
         */
        InterviewEvaluationDocument document =
                interviewEvaluationMapper.toDocument(

                        session,

                        createAnalysisResponse(

                                SECOND_QUESTION_ID,

                                FIRST_QUESTION_ID
                        ),

                        NOW
                );

        stubStoredEvaluation(document);

        var response = retrieveEvaluation();

        assertEquals(
                InterviewEvaluationStatus.COMPLETED,
                response.session().interviewEvaluationStatus()
        );

        assertNotNull(response.report());

        assertEquals(
                NOW,
                response.report().evaluatedAt()
        );

        assertEquals(
                65,
                response.report()
                        .interviewPerformance()
                        .overallScore()
        );

        var reviews =
                response.report()
                        .questionByQuestionReview()
                        .questions();

        assertEquals(
                2,
                reviews.size()
        );

        assertEquals(
                2,
                response.report()
                        .questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        assertEquals(
                List.of(

                        FIRST_QUESTION_ID,

                        SECOND_QUESTION_ID
                ),

                reviews.stream()

                        .map(
                                InterviewQuestionReviewResponseDto
                                        ::questionId
                        )

                        .toList()
        );

        var firstReview = reviews.getFirst();

        assertEquals(
                "Explain dependency injection.",
                firstReview.question()
        );

        assertEquals(
                "Candidate main answer.",
                firstReview.answerText()
        );

        assertEquals(
                QuestionCategory.TECHNICAL_SKILL,
                firstReview.category()
        );

        assertEquals(
                List.of("Java"),
                firstReview.skills()
        );

        assertEquals(
                70,
                firstReview.score()
        );

        assertEquals(
                "Illustrative ideal answer.",
                firstReview.benchmarkIdealAnswer()
        );

        /*
         * Two associated follow-ups must not create
         * additional frontend question reviews.
         *
         * The third generated main question was not asked.
         */
        assertFalse(
                reviews.stream()
                        .anyMatch(review ->
                                THIRD_QUESTION_ID.equals(
                                        review.questionId()
                                )
                        )
        );

        verifyNoInteractions(

                interviewAnalysisClientProvider,

                interviewAnalysisClient,

                transactionManager
        );

        verify(interviewEvaluationRepository, never())
                .insert(any(InterviewEvaluationDocument.class));

        verifyNoCompletionUpdate();

        verifyNoFailureUpdate();
    }

    @Test
    void shouldRejectCompletedEvaluationWithoutPersistedResult() {

        InterviewSession session =
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.COMPLETED,

                        InterviewEvaluationStatus.COMPLETED,

                        EVALUATION_ID
                );

        stubReadableSession(session);

        stubNoStoredEvaluation();

        assertRetrievalFailure(
                InterviewSessionException.Code.PERSISTENCE_FAILED
        );

        verifyNoInteractions(

                interviewQuestionsRepository,

                interviewAnswerRepository,

                interviewAnalysisClientProvider,

                interviewAnalysisClient
        );

        verifyNoCompletionUpdate();

        verifyNoFailureUpdate();
    }

    @Test
    void shouldRejectReportWhenEvaluationDoesNotMatchMainAnswers() {

        InterviewSession session =
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.COMPLETED,

                        InterviewEvaluationStatus.COMPLETED,

                        EVALUATION_ID
                );

        stubReadableSession(session);

        stubQuestionContext(

                InterviewType.ROLE_BASED,

                true
        );

        InterviewEvaluationDocument document =
                interviewEvaluationMapper.toDocument(

                        session,

                        createAnalysisResponse(

                                FIRST_QUESTION_ID,

                                THIRD_QUESTION_ID
                        ),

                        NOW
                );

        stubStoredEvaluation(document);

        assertRetrievalFailure(
                InterviewSessionException.Code.PERSISTENCE_FAILED
        );

        verifyNoInteractions(

                interviewAnalysisClientProvider,

                interviewAnalysisClient
        );

        verifyNoCompletionUpdate();

        verifyNoFailureUpdate();
    }

    @Test
    void shouldRejectEvaluationRetrievalForUnownedInterview() {

        when(
                interviewSessionRepository
                        .findByInterviewSessionIdAndCandidateId(

                                SESSION_ID,

                                CANDIDATE_ID
                        )
        ).thenReturn(Optional.empty());

        assertRetrievalFailure(
                InterviewSessionException.Code
                        .INTERVIEW_SESSION_NOT_FOUND
        );

        verifyNoInteractions(

                interviewEvaluationRepository,

                interviewQuestionsRepository,

                interviewAnswerRepository,

                interviewAnalysisClientProvider,

                interviewAnalysisClient,

                transactionManager
        );
    }

    @Test
    void shouldReturnExistingEvaluationReportWithoutInvokingAi() {

        InterviewSession session =
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.COMPLETED,

                        InterviewEvaluationStatus.COMPLETED,

                        EVALUATION_ID
                );

        stubSession(session);

        stubReadableSession(session);

        stubStoredEvaluation(
                createStoredEvaluation(session)
        );

        stubQuestionContext(

                InterviewType.ROLE_BASED,

                true
        );

        var response =
                interviewEvaluationService.evaluateInterviewReport(

                        CANDIDATE_ID,

                        SESSION_ID
                );

        assertEquals(
                InterviewEvaluationStatus.COMPLETED,
                response.session().interviewEvaluationStatus()
        );

        assertNotNull(response.report());

        assertEquals(
                2,
                response.report()
                        .questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        verifyNoInteractions(

                interviewAnalysisClientProvider,

                interviewAnalysisClient
        );

        verify(interviewEvaluationRepository, never())
                .insert(any(InterviewEvaluationDocument.class));

        verifyNoCompletionUpdate();

        verifyNoFailureUpdate();
    }

    @Test
    void shouldGenerateEvaluationAndReturnFrontendReport() {

        stubSession(
                createSession(

                        InterviewType.ROLE_BASED,

                        InterviewStatus.COMPLETED,

                        InterviewEvaluationStatus.NOT_STARTED,

                        null
                )
        );

        stubQuestionContext(

                InterviewType.ROLE_BASED,

                true
        );

        AtomicReference<InterviewEvaluationDocument> storedDocument =
                new AtomicReference<>();

        when(
                interviewEvaluationRepository
                        .findByInterviewSessionIdAndCandidateId(

                                SESSION_ID,

                                CANDIDATE_ID
                        )
        ).thenAnswer(
                invocation ->
                        Optional.ofNullable(
                                storedDocument.get()
                        )
        );

        when(
                interviewAnalysisClientProvider.getIfAvailable()
        ).thenReturn(interviewAnalysisClient);

        when(
                interviewSessionRepository
                        .markInterviewEvaluationProcessing(

                                eq(SESSION_ID),

                                eq(CANDIDATE_ID),

                                any(String.class),

                                any(Instant.class)
                        )
        ).thenAnswer(invocation -> {

            String evaluationId =
                    invocation.getArgument(2);

            currentSession.set(
                    createSession(

                            InterviewType.ROLE_BASED,

                            InterviewStatus.COMPLETED,

                            InterviewEvaluationStatus.PROCESSING,

                            evaluationId
                    )
            );

            return 1;
        });

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenReturn(validAnalysisResponse());

        when(
                interviewEvaluationRepository.insert(
                        any(InterviewEvaluationDocument.class)
                )
        ).thenAnswer(invocation -> {

            InterviewEvaluationDocument document =
                    invocation.getArgument(0);

            storedDocument.set(document);

            return document;
        });

        when(
                interviewSessionRepository
                        .markInterviewEvaluationCompleted(

                                eq(SESSION_ID),

                                eq(CANDIDATE_ID),

                                any(String.class),

                                any(Instant.class)
                        )
        ).thenAnswer(invocation -> {

            String evaluationId =
                    invocation.getArgument(2);

            currentSession.set(
                    createSession(

                            InterviewType.ROLE_BASED,

                            InterviewStatus.COMPLETED,

                            InterviewEvaluationStatus.COMPLETED,

                            evaluationId
                    )
            );

            return 1;
        });

        when(
                interviewSessionRepository
                        .findByInterviewSessionIdAndCandidateId(

                                SESSION_ID,

                                CANDIDATE_ID
                        )
        ).thenAnswer(
                invocation ->
                        Optional.of(currentSession.get())
        );

        var response =
                interviewEvaluationService.evaluateInterviewReport(

                        CANDIDATE_ID,

                        SESSION_ID
                );

        assertEquals(
                InterviewEvaluationStatus.COMPLETED,
                response.session().interviewEvaluationStatus()
        );

        assertNotNull(response.report());

        assertNotNull(storedDocument.get());

        assertEquals(
                storedDocument.get().createdAt(),
                response.report().evaluatedAt()
        );

        assertEquals(
                65,
                response.report()
                        .interviewPerformance()
                        .overallScore()
        );

        assertEquals(
                2,
                response.report()
                        .questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        verify(interviewAnalysisClient, times(1))
                .analyzeRoleBased(
                        createRoleBasedRequest()
                );

        verify(interviewEvaluationRepository, times(1))
                .insert(any(InterviewEvaluationDocument.class));

        verifyNoFailureUpdate();
    }

    private void stubReadableSession(
            InterviewSession session
    ) {

        when(
                interviewSessionRepository
                        .findByInterviewSessionIdAndCandidateId(

                                SESSION_ID,

                                CANDIDATE_ID
                        )
        ).thenReturn(
                Optional.of(session)
        );
    }

    private InterviewEvaluationResponseDto retrieveEvaluation() {

        return interviewEvaluationService
                .getInterviewEvaluation(

                        CANDIDATE_ID,

                        SESSION_ID
                );
    }

    private void assertRetrievalFailure(
            InterviewSessionException.Code expectedCode
    ) {

        InterviewSessionException exception =
                assertThrows(

                        InterviewSessionException.class,

                        this::retrieveEvaluation
                );

        assertEquals(
                expectedCode,
                exception.getCode()
        );
    }

    // Batch 11E: duplicate requests, recovery and response boundaries.

    @Test
    void shouldRejectConcurrentEvaluationWhileFirstRequestWaitsForAi()
            throws Exception {

        stubNewEvaluation(InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED);
        stubSuccessfulPersistence();

        CountDownLatch aiEntered = new CountDownLatch(1);
        CountDownLatch releaseAi = new CountDownLatch(1);

        when(interviewAnalysisClient.analyzeRoleBased(createRoleBasedRequest()))
                .thenAnswer(invocation -> {
                    aiEntered.countDown();
                    assertTrue(releaseAi.await(10, TimeUnit.SECONDS),
                            "Timed out waiting to release mock AI");
                    return validAnalysisResponse();
                });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<InterviewEvaluationDocument> first = executor.submit(this::evaluate);
            assertTrue(aiEntered.await(10, TimeUnit.SECONDS),
                    "First request did not reach mock AI");

            assertEquals(InterviewEvaluationStatus.PROCESSING,
                    currentSession.get().interviewEvaluationStatus());

            Future<InterviewSessionException> duplicate = executor.submit(() ->
                    assertThrows(InterviewSessionException.class, this::evaluate));

            InterviewSessionException failure = duplicate.get(10, TimeUnit.SECONDS);
            assertEquals(InterviewSessionException.Code.INTERVIEW_EVALUATION_IN_PROGRESS,
                    failure.getCode());

            releaseAi.countDown();
            InterviewEvaluationDocument result = first.get(10, TimeUnit.SECONDS);
            assertEquals(currentSession.get().interviewEvaluationId(),
                    result.interviewEvaluationId());
        } finally {
            releaseAi.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS),
                    "Evaluation test threads did not terminate");
        }

        verify(interviewSessionRepository, times(1))
                .markInterviewEvaluationProcessing(eq(SESSION_ID), eq(CANDIDATE_ID),
                        any(String.class), any(Instant.class));
        verify(interviewAnalysisClient, times(1)).analyzeRoleBased(createRoleBasedRequest());
        verify(interviewEvaluationRepository, times(1))
                .insert(any(InterviewEvaluationDocument.class));
        verify(interviewSessionRepository, times(1))
                .markInterviewEvaluationCompleted(eq(SESSION_ID), eq(CANDIDATE_ID),
                        eq(currentSession.get().interviewEvaluationId()), any(Instant.class));
        verifyNoFailureUpdate();
    }

    @Test
    void shouldRecoverSameEvaluationAfterMongoInsertAndFailedPostgresUpdate() {

        stubNewEvaluation(InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED);

        AtomicReference<InterviewEvaluationDocument> storedDocument =
                new AtomicReference<>();

        when(interviewAnalysisClient.analyzeRoleBased(createRoleBasedRequest()))
                .thenReturn(validAnalysisResponse());
        when(interviewEvaluationRepository.insert(any(InterviewEvaluationDocument.class)))
                .thenAnswer(invocation -> {
                    InterviewEvaluationDocument document = invocation.getArgument(0);
                    storedDocument.set(document);
                    return document;
                });
        when(interviewSessionRepository.markInterviewEvaluationCompleted(
                eq(SESSION_ID), eq(CANDIDATE_ID), any(String.class), any(Instant.class)))
                .thenReturn(0)
                .thenAnswer(invocation -> {
                    String evaluationId = invocation.getArgument(2);
                    currentSession.set(createSession(InterviewType.ROLE_BASED,
                            InterviewStatus.COMPLETED, InterviewEvaluationStatus.COMPLETED,
                            evaluationId));
                    return 1;
                });

        InterviewSessionException firstFailure =
                assertThrows(InterviewSessionException.class, this::evaluate);
        assertEquals(InterviewSessionException.Code.PERSISTENCE_FAILED, firstFailure.getCode());
        assertEquals("Interview evaluation status update failed", firstFailure.getMessage());
        assertNotNull(storedDocument.get());
        assertEquals(InterviewEvaluationStatus.PROCESSING,
                currentSession.get().interviewEvaluationStatus());
        String originalId = currentSession.get().interviewEvaluationId();
        assertEquals(originalId, storedDocument.get().interviewEvaluationId());

        // Simulate the Mongo document surviving the PostgreSQL rollback.
        stubStoredEvaluation(storedDocument.get());

        InterviewEvaluationDocument recovered = evaluate();
        assertSame(storedDocument.get(), recovered);
        assertEquals(originalId, recovered.interviewEvaluationId());
        assertEquals(InterviewEvaluationStatus.COMPLETED,
                currentSession.get().interviewEvaluationStatus());

        stubReadableSession(currentSession.get());
        var report = retrieveEvaluation();
        assertNotNull(report.report());
        assertEquals(InterviewEvaluationStatus.COMPLETED,
                report.session().interviewEvaluationStatus());

        verify(interviewAnalysisClient, times(1)).analyzeRoleBased(createRoleBasedRequest());
        verify(interviewEvaluationRepository, times(1))
                .insert(any(InterviewEvaluationDocument.class));
        verify(interviewSessionRepository, times(1))
                .markInterviewEvaluationProcessing(eq(SESSION_ID), eq(CANDIDATE_ID),
                        eq(originalId), any(Instant.class));
        verify(interviewSessionRepository, times(2))
                .markInterviewEvaluationCompleted(eq(SESSION_ID), eq(CANDIDATE_ID),
                        eq(originalId), any(Instant.class));
        verify(transactionManager).rollback(any());
        verifyNoFailureUpdate();
    }

    @Test
    void shouldNotInvokeAiAgainAfterUncertainAiOutcome() {

        stubNewEvaluation(InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED);
        when(interviewAnalysisClient.analyzeRoleBased(createRoleBasedRequest()))
                .thenThrow(new InterviewSessionException(
                        InterviewSessionException.Code.SERVICE_UNAVAILABLE,
                        "AI interview analysis outcome unavailable"));

        assertFailure(InterviewSessionException.Code.SERVICE_UNAVAILABLE);
        String originalId = currentSession.get().interviewEvaluationId();
        assertNotNull(originalId);
        assertFailure(InterviewSessionException.Code.INTERVIEW_EVALUATION_IN_PROGRESS);

        stubReadableSession(currentSession.get());
        var response = retrieveEvaluation();
        assertEquals(InterviewEvaluationStatus.PROCESSING,
                response.session().interviewEvaluationStatus());
        assertNull(response.report());
        assertEquals(originalId, currentSession.get().interviewEvaluationId());

        verify(interviewAnalysisClient, times(1)).analyzeRoleBased(createRoleBasedRequest());
        verify(interviewSessionRepository, times(1))
                .markInterviewEvaluationProcessing(eq(SESSION_ID), eq(CANDIDATE_ID),
                        eq(originalId), any(Instant.class));
        verify(interviewEvaluationRepository, never())
                .insert(any(InterviewEvaluationDocument.class));
        verifyNoCompletionUpdate();
        verifyNoFailureUpdate();
    }

    private enum MismatchedIdentifier {
        EVALUATION_ID, SESSION_ID, CANDIDATE_ID
    }

    @ParameterizedTest
    @EnumSource(MismatchedIdentifier.class)
    void shouldRejectStoredEvaluationWithMismatchedIdentifier(
            MismatchedIdentifier field) {

        InterviewSession session = createSession(InterviewType.ROLE_BASED,
                InterviewStatus.COMPLETED, InterviewEvaluationStatus.COMPLETED,
                EVALUATION_ID);
        stubSession(session);
        stubReadableSession(session);
        InterviewEvaluationDocument valid = createStoredEvaluation(session);
        String differentId = new ObjectId().toHexString();
        InterviewEvaluationDocument invalid = new InterviewEvaluationDocument(
                field == MismatchedIdentifier.EVALUATION_ID ? differentId : valid.interviewEvaluationId(),
                field == MismatchedIdentifier.SESSION_ID ? differentId : valid.interviewSessionId(),
                field == MismatchedIdentifier.CANDIDATE_ID ? differentId : valid.candidateId(),
                valid.interviewPerformance(), valid.summary(), valid.performanceAtAGlance(),
                valid.hardSkills(), valid.softSkills(), valid.behavioralSkills(),
                valid.whatsWorking(), valid.whatToImprove(), valid.questionByQuestionReview(),
                valid.createdAt());
        stubStoredEvaluation(invalid);

        InterviewSessionException postFailure =
                assertThrows(InterviewSessionException.class, this::evaluate);
        InterviewSessionException getFailure =
                assertThrows(InterviewSessionException.class, this::retrieveEvaluation);
        assertEquals(InterviewSessionException.Code.PERSISTENCE_FAILED, postFailure.getCode());
        assertEquals(InterviewSessionException.Code.PERSISTENCE_FAILED, getFailure.getCode());
        assertEquals("Stored interview evaluation is inconsistent", postFailure.getMessage());
        assertEquals("Stored interview evaluation is inconsistent", getFailure.getMessage());

        verifyNoInteractions(interviewQuestionsRepository, interviewAnswerRepository,
                interviewAnalysisClientProvider, interviewAnalysisClient);
        verify(interviewEvaluationRepository, never())
                .insert(any(InterviewEvaluationDocument.class));
        verifyNoEvaluationClaim();
        verifyNoCompletionUpdate();
        verifyNoFailureUpdate();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void shouldRejectInvalidMainQuestionTextBeforeClaim(String invalidText) {

        stubSession(createSession(InterviewType.ROLE_BASED,
                InterviewStatus.COMPLETED, InterviewEvaluationStatus.NOT_STARTED, null));
        stubNoStoredEvaluation();
        InterviewQuestionsDocument questions = stubQuestions(InterviewType.ROLE_BASED);
        questions.getQuestions().getFirst().setQuestion(invalidText);

        InterviewSessionException failure =
                assertThrows(InterviewSessionException.class, this::evaluate);
        assertEquals(InterviewSessionException.Code.PERSISTENCE_FAILED, failure.getCode());
        assertEquals("Interview question data is invalid", failure.getMessage());
        verifyNoInteractions(interviewAnswerRepository, interviewAnalysisClientProvider,
                interviewAnalysisClient);
        verifyNoEvaluationClaim();
        verifyNoCompletionUpdate();
        verifyNoFailureUpdate();
    }

    private enum InvalidAnswerText {
        MAIN_ANSWER, FOLLOW_UP_QUESTION, FOLLOW_UP_ANSWER
    }

    @ParameterizedTest
    @EnumSource(InvalidAnswerText.class)
    void shouldRejectNullAnswersOrBlankFollowUpQuestionBeforeClaim(
            InvalidAnswerText field
    ) {

        stubSession(
                createSession(
                        InterviewType.ROLE_BASED,
                        InterviewStatus.COMPLETED,
                        InterviewEvaluationStatus.NOT_STARTED,
                        null
                )
        );

        stubNoStoredEvaluation();

        InterviewAnswerDocument firstAnswer =
                stubQuestionContext(
                        InterviewType.ROLE_BASED,
                        true
                );

        switch (field) {
            case MAIN_ANSWER ->
                    firstAnswer.setAnswerText(null);

            case FOLLOW_UP_QUESTION ->
                    firstAnswer.getFollowUps()
                            .getFirst()
                            .setQuestion("   ");

            case FOLLOW_UP_ANSWER ->
                    firstAnswer.getFollowUps()
                            .getFirst()
                            .setAnswerText(null);
        }

        InterviewSessionException failure =
                assertThrows(
                        InterviewSessionException.class,
                        this::evaluate
                );

        assertEquals(
                InterviewSessionException.Code.PERSISTENCE_FAILED,
                failure.getCode()
        );

        assertEquals(
                field == InvalidAnswerText.MAIN_ANSWER
                        ? "Persisted interview answer is invalid"
                        : "Interview contains an incomplete follow-up answer",
                failure.getMessage()
        );

        verifyNoInteractions(
                interviewAnalysisClientProvider,
                interviewAnalysisClient
        );

        verifyNoEvaluationClaim();
        verifyNoCompletionUpdate();
        verifyNoFailureUpdate();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void shouldRejectInvalidTargetRoleBeforeClaim(String invalidRole) {

        InterviewSession original = createSession(InterviewType.ROLE_BASED,
                InterviewStatus.COMPLETED, InterviewEvaluationStatus.NOT_STARTED, null);
        stubSession(withRoleAndRecordings(original, invalidRole, null, null));
        stubNoStoredEvaluation();
        stubQuestionContext(InterviewType.ROLE_BASED, true);
        when(interviewAnalysisClientProvider.getIfAvailable()).thenReturn(interviewAnalysisClient);

        InterviewSessionException failure =
                assertThrows(InterviewSessionException.class, this::evaluate);
        assertEquals(InterviewSessionException.Code.PERSISTENCE_FAILED, failure.getCode());
        assertEquals("Role based interview context is invalid", failure.getMessage());
        verifyNoInteractions(interviewAnalysisClient);
        verifyNoEvaluationClaim();
        verifyNoCompletionUpdate();
        verifyNoFailureUpdate();
    }

    @Test
    void shouldSerializeOnlyCandidateFacingEvaluationFields() {

        InterviewSession original = createSession(InterviewType.ROLE_BASED,
                InterviewStatus.COMPLETED, InterviewEvaluationStatus.COMPLETED, EVALUATION_ID);
        String audioUrl = "https://example.invalid/private/audio?snapshot=unit-test";
        String videoUrl = "https://example.invalid/private/video?snapshot=unit-test";
        InterviewSession session = withRoleAndRecordings(original, original.targetRole(),
                audioUrl, videoUrl);
        stubReadableSession(session);
        stubStoredEvaluation(createStoredEvaluation(session));
        stubQuestionContext(InterviewType.ROLE_BASED, true);

        var response = retrieveEvaluation();
        var json = JsonMapper.builder().build().writeValueAsString(response);

        assertTrue(json.contains("\"interviewEvaluationStatus\":\"COMPLETED\""));
        assertTrue(json.contains("\"report\""));
        assertTrue(json.contains("\"questionByQuestionReview\""));
        assertTrue(json.contains("Candidate main answer."));
        assertTrue(json.contains("Explain dependency injection."));

        for (String internalField : List.of("candidateId", "interviewEvaluationId",
                "interviewEvaluationUpdatedAt", "audioBlobUrl", "videoBlobUrl",
                "audioUpdatedAt", "videoUpdatedAt", "usage", "followUps",
                "decisionAttemptId", "version", "uploadUrl")) {
            assertFalse(json.contains("\"" + internalField + "\""),
                    "Unexpected JSON field: " + internalField);
        }
        assertFalse(json.contains(audioUrl));
        assertFalse(json.contains(videoUrl));
        assertFalse(json.contains(CANDIDATE_ID.toString()));
        assertFalse(json.contains(EVALUATION_ID.toString()));
        assertFalse(json.contains("Candidate follow-up answer."));
        assertFalse(json.contains("Can you provide a practical example?"));
        verifyNoInteractions(interviewAnalysisClientProvider, interviewAnalysisClient,
                transactionManager);
    }

    private void verifyNoEvaluationClaim() {
        verify(interviewSessionRepository, never())
                .markInterviewEvaluationProcessing(any(), any(), any(), any());
    }

    private InterviewSession withRoleAndRecordings(InterviewSession source,
                                                   String role, String audioUrl, String videoUrl) {
        return new InterviewSession(source.interviewSessionId(), source.candidateId(),
                source.cvId(), source.jdId(), source.interviewType(), role,
                source.minExperience(), source.maxExperience(), source.selectedSkills(),
                source.status(), source.totalQuestions(), source.createdAt(), source.updatedAt(),
                source.startedAt(), source.completedAt(), source.terminatedAt(),
                audioUrl, videoUrl, audioUrl == null ? null : NOW, videoUrl == null ? null : NOW,
                source.interviewEvaluationId(), source.interviewEvaluationStatus(),
                source.interviewEvaluationUpdatedAt());
    }

    @Test
    void shouldEvaluateInterviewWithEmptyMainAnswer() {

        stubNewEvaluation(
                InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED
        );

        var firstAnswer =
                stubQuestionContext(
                        InterviewType.ROLE_BASED,
                        true
                );

        firstAnswer.setAnswerText("");

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenReturn(validAnalysisResponse());

        stubSuccessfulPersistence();

        var result = evaluate();

        assertNotNull(result);

        assertEquals(
                2,
                result.questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        assertTrue(
                result.questionByQuestionReview()
                        .questions()
                        .stream()
                        .anyMatch(question ->
                                FIRST_QUESTION_ID.equals(
                                        question.questionId()
                                )
                        )
        );

        verify(interviewAnalysisClient, times(1))
                .analyzeRoleBased(createRoleBasedRequest());

        verify(interviewEvaluationRepository)
                .insert(any(InterviewEvaluationDocument.class));

        verifyNoFailureUpdate();
    }

    @Test
    void shouldEvaluateInterviewWithEmptyFollowUpAnswers() {

        stubNewEvaluation(
                InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED
        );

        var firstAnswer =
                stubQuestionContext(
                        InterviewType.ROLE_BASED,
                        true
                );

        firstAnswer.getFollowUps()
                .forEach(followUp ->
                        followUp.setAnswerText("")
                );

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenReturn(validAnalysisResponse());

        stubSuccessfulPersistence();

        var result = evaluate();

        assertNotNull(result);

        assertEquals(
                2,
                result.questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        verify(interviewAnalysisClient, times(1))
                .analyzeRoleBased(createRoleBasedRequest());

        verify(interviewEvaluationRepository)
                .insert(any(InterviewEvaluationDocument.class));

        verifyNoFailureUpdate();
    }

    @Test
    void shouldEvaluateInterviewWithAllEmptySubmittedAnswers() {

        stubNewEvaluation(
                InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED
        );

        var firstAnswer =
                createAnswer(FIRST_QUESTION_ID, 1);

        var secondAnswer =
                createAnswer(SECOND_QUESTION_ID, 2);

        firstAnswer.setAnswerText("");
        secondAnswer.setAnswerText("");

        var followUp = createFollowUp(true);
        followUp.setAnswerText("");

        firstAnswer.getFollowUps().add(followUp);

        when(
                interviewAnswerRepository
                        .findByInterviewSessionIdAndCandidateIdOrderBySequenceNumberAsc(
                                SESSION_ID,
                                CANDIDATE_ID
                        )
        ).thenReturn(
                List.of(firstAnswer, secondAnswer)
        );

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenReturn(validAnalysisResponse());

        stubSuccessfulPersistence();

        var result = evaluate();

        assertNotNull(result);

        assertEquals(
                2,
                result.questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        verify(interviewAnalysisClient, times(1))
                .analyzeRoleBased(createRoleBasedRequest());

        verify(interviewEvaluationRepository)
                .insert(any(InterviewEvaluationDocument.class));

        verifyNoFailureUpdate();
    }

    @Test
    void shouldPreserveEmptyAnswerInEvaluationReport() {

        InterviewSession session =
                createSession(
                        InterviewType.ROLE_BASED,
                        InterviewStatus.COMPLETED,
                        InterviewEvaluationStatus.COMPLETED,
                        EVALUATION_ID
                );

        stubReadableSession(session);

        var firstAnswer =
                stubQuestionContext(
                        InterviewType.ROLE_BASED,
                        true
                );

        firstAnswer.setAnswerText("");

        stubStoredEvaluation(
                createStoredEvaluation(session)
        );

        var response = retrieveEvaluation();

        assertNotNull(response.report());

        var question =
                response.report()
                        .questionByQuestionReview()
                        .questions()
                        .stream()
                        .filter(review ->
                                FIRST_QUESTION_ID.equals(
                                        review.questionId()
                                )
                        )
                        .findFirst()
                        .orElseThrow();

        assertEquals("", question.answerText());

        var json = JsonMapper.builder()
                .build()
                .writeValueAsString(response);

        assertTrue(
                json.contains("\"answerText\":\"\"")
        );

        verifyNoInteractions(
                interviewAnalysisClientProvider,
                interviewAnalysisClient,
                transactionManager
        );
    }

    @Test
    void shouldRejectAiEvaluationThatOmitsEmptyAnswer() {

        stubNewEvaluation(
                InterviewType.ROLE_BASED,
                InterviewEvaluationStatus.NOT_STARTED
        );

        var firstAnswer =
                stubQuestionContext(
                        InterviewType.ROLE_BASED,
                        true
                );

        firstAnswer.setAnswerText("");

        when(
                interviewAnalysisClient.analyzeRoleBased(
                        createRoleBasedRequest()
                )
        ).thenReturn(
                createAnalysisResponse(SECOND_QUESTION_ID)
        );

        when(
                interviewSessionRepository
                        .markInterviewEvaluationFailed(
                                eq(SESSION_ID),
                                eq(CANDIDATE_ID),
                                any(String.class),
                                any(Instant.class)
                        )
        ).thenReturn(1);

        assertFailure(
                InterviewSessionException.Code
                        .INTERVIEW_ANALYSIS_REQUEST_FAILED
        );

        verify(interviewEvaluationRepository, never())
                .insert(any(InterviewEvaluationDocument.class));

        verifyNoCompletionUpdate();
    }

}
