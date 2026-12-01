package org.welhire.b2c.interview.internal.service;

import org.bson.types.ObjectId;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.QuestionCategory;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.client.NextQuestionClient;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionRequest;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionResponse;
import org.welhire.b2c.interview.internal.document.InterviewAnswerDocument;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;
import org.welhire.b2c.interview.internal.mapper.InterviewAnswerMapper;
import org.welhire.b2c.interview.internal.mapper.InterviewQuestionsMapper;
import org.welhire.b2c.interview.internal.model.AnswerSubmissionToken;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewAnswerRepository;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.web.dto.InterviewAnswerRequestDto;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewQuestionServiceTest {

    private static final String CANDIDATE_ID =
            new ObjectId().toHexString();

    private static final String SESSION_ID =
            new ObjectId().toHexString();

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final String FIRST_QUESTION_ID =
            new ObjectId().toHexString();

    private static final String SECOND_QUESTION_ID =
            new ObjectId().toHexString();

    private static final String THIRD_QUESTION_ID =
            new ObjectId().toHexString();

    private static final String FIRST_QUESTION =
            "Explain dependency injection.";

    private static final String SECOND_QUESTION =
            "Explain Spring Boot auto-configuration.";

    private static final String THIRD_QUESTION =
            "Explain Java streams.";

    private static final String MAIN_ANSWER =
            "Dependency injection provides object dependencies.";

    private static ValidatorFactory validatorFactory;

    @Mock
    private InterviewSessionRepository interviewSessionRepository;

    @Mock
    private InterviewQuestionsRepository interviewQuestionsRepository;

    @Mock
    private InterviewAnswerRepository interviewAnswerRepository;

    @Mock
    private ObjectProvider<NextQuestionClient> nextQuestionClientProvider;

    @Mock
    private NextQuestionClient nextQuestionClient;

    @Mock
    private PlatformTransactionManager transactionManager;

    private final InterviewQuestionsMapper interviewQuestionsMapper =
            Mappers.getMapper(
                    InterviewQuestionsMapper.class
            );

    private final InterviewAnswerMapper interviewAnswerMapper =
            Mappers.getMapper(
                    InterviewAnswerMapper.class
            );

    private InterviewQuestionService interviewQuestionService;

    private InterviewQuestionsDocument questionsDocument;

    private InterviewSession session;

    private Map<String, InterviewAnswerDocument> persistedAnswers;

    @BeforeAll
    static void initializeValidator() {

        validatorFactory =
                Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeValidator() {

        validatorFactory.close();
    }

    @BeforeEach
    void setUp() {

        session = createSession(
                InterviewStatus.IN_PROGRESS
        );

        questionsDocument =
                createQuestionsDocument();

        persistedAnswers = new HashMap<>();

        lenient().when(
                transactionManager.getTransaction(any())
        ).thenAnswer(
                invocation -> new SimpleTransactionStatus()
        );

        lenient().when(
                interviewSessionRepository
                        .findByInterviewSessionIdAndCandidateIdForUpdate(
                                SESSION_ID,
                                CANDIDATE_ID
                        )
        ).thenAnswer(
                invocation -> Optional.of(session)
        );

        lenient().when(
                interviewQuestionsRepository.findById(
                        SESSION_ID
                )
        ).thenReturn(
                Optional.of(questionsDocument)
        );

        lenient().when(
                interviewAnswerRepository
                        .findByInterviewSessionIdAndCandidateIdOrderBySequenceNumberAsc(
                                SESSION_ID,
                                CANDIDATE_ID
                        )
        ).thenAnswer(
                invocation -> new ArrayList<>(
                        persistedAnswers.values()
                )
        );

        lenient().when(
                interviewAnswerRepository.findById(any(String.class))
        ).thenAnswer(
                invocation -> Optional.ofNullable(
                        persistedAnswers.get(
                                invocation.getArgument(0)
                        )
                )
        );

        lenient().when(
                interviewAnswerRepository.insert(
                        any(InterviewAnswerDocument.class)
                )
        ).thenAnswer(invocation -> {

            InterviewAnswerDocument answer =
                    invocation.getArgument(0);

            answer.setVersion(0L);

            persistedAnswers.put(
                    answer.getQuestionId(),
                    answer
            );

            return answer;
        });

        lenient().when(
                interviewAnswerRepository.save(
                        any(InterviewAnswerDocument.class)
                )
        ).thenAnswer(invocation -> {

            InterviewAnswerDocument answer =
                    invocation.getArgument(0);

            answer.setVersion(
                    answer.getVersion() + 1
            );

            persistedAnswers.put(
                    answer.getQuestionId(),
                    answer
            );

            return answer;
        });

        lenient().when(
                interviewQuestionsRepository.save(
                        any(InterviewQuestionsDocument.class)
                )
        ).thenAnswer(invocation -> {

            InterviewQuestionsDocument document =
                    invocation.getArgument(0);

            document.setVersion(
                    document.getVersion() + 1
            );

            return document;
        });

        lenient().when(
                nextQuestionClientProvider.getIfAvailable()
        ).thenReturn(nextQuestionClient);

        interviewQuestionService =
                new InterviewQuestionService(

                        interviewSessionRepository,

                        interviewQuestionsRepository,

                        interviewAnswerRepository,

                        interviewQuestionsMapper,

                        interviewAnswerMapper,

                        nextQuestionClientProvider,

                        validatorFactory.getValidator(),

                        transactionManager
                );
    }

    @Test
    void shouldReturnFirstMainQuestion() {

        var response =
                interviewQuestionService.getCurrentQuestion(
                        CANDIDATE_ID,
                        SESSION_ID
                );

        assertEquals(
                FIRST_QUESTION_ID,
                response.currentQuestion().questionId()
        );

        assertFalse(
                response.currentQuestion().followUp()
        );

        assertEquals(
                AnswerSubmissionToken.mainQuestion(
                        FIRST_QUESTION_ID
                ),
                response.currentQuestion().answerToken()
        );

        assertEquals(3, response.totalQuestions());

        assertEquals(0, response.answeredQuestions());

        assertFalse(response.allQuestionsAnswered());

        assertFalse(
                response.nextQuestionDecisionPending()
        );

        verifyNoInteractions(nextQuestionClient);
    }

    @Test
    void shouldPersistFollowUpAgainstParentQuestion() {

        when(
                nextQuestionClient.getNextQuestion(
                        any(NextQuestionRequest.class)
                )
        ).thenReturn(
                followUpResponse("Can you provide an example?")
        );

        var response =
                submitMainAnswer(
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                );

        assertTrue(
                response.currentQuestion().followUp()
        );

        assertEquals(
                FIRST_QUESTION_ID,
                response.currentQuestion().questionId()
        );

        assertEquals(
                FIRST_QUESTION_ID,
                questionsDocument.getCurrentQuestionId()
        );

        assertEquals(0, response.answeredQuestions());

        var answer =
                persistedAnswers.get(
                        FIRST_QUESTION_ID
                );

        assertEquals(
                MAIN_ANSWER,
                answer.getAnswerText()
        );

        assertEquals(
                1,
                answer.getFollowUps().size()
        );

        assertNull(
                answer.getFollowUps()
                        .getFirst()
                        .getAnswerText()
        );

        assertNull(
                answer.getDecisionAttemptId()
        );

        verify(nextQuestionClient).getNextQuestion(
                new NextQuestionRequest(
                        SESSION_ID,
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                )
        );
    }

    @Test
    void shouldSupportMultipleFollowUps() {

        when(
                nextQuestionClient.getNextQuestion(
                        any(NextQuestionRequest.class)
                )
        ).thenReturn(
                followUpResponse("First follow-up"),
                followUpResponse("Second follow-up"),
                nextMainResponse(
                        SECOND_QUESTION_ID,
                        SECOND_QUESTION
                )
        );

        var first =
                submitMainAnswer(
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                );

        var second =
                interviewQuestionService.submitAnswer(
                        CANDIDATE_ID,
                        SESSION_ID,
                        new InterviewAnswerRequestDto(

                                FIRST_QUESTION_ID,

                                "First follow-up answer",

                                first.currentQuestion()
                                        .answerToken()
                        )
                );

        assertTrue(
                second.currentQuestion().followUp()
        );

        assertNotEquals(
                first.currentQuestion().answerToken(),
                second.currentQuestion().answerToken()
        );

        var next =
                interviewQuestionService.submitAnswer(
                        CANDIDATE_ID,
                        SESSION_ID,
                        new InterviewAnswerRequestDto(

                                FIRST_QUESTION_ID,

                                "Second follow-up answer",

                                second.currentQuestion()
                                        .answerToken()
                        )
                );

        assertEquals(
                SECOND_QUESTION_ID,
                next.currentQuestion().questionId()
        );

        assertFalse(
                next.currentQuestion().followUp()
        );

        assertEquals(1, next.answeredQuestions());

        var answer =
                persistedAnswers.get(
                        FIRST_QUESTION_ID
                );

        assertEquals(
                2,
                answer.getFollowUps().size()
        );

        assertEquals(
                "First follow-up answer",
                answer.getFollowUps()
                        .getFirst()
                        .getAnswerText()
        );

        assertEquals(
                "Second follow-up answer",
                answer.getFollowUps()
                        .getLast()
                        .getAnswerText()
        );

        assertEquals(
                1,
                persistedAnswers.size()
        );

        verify(nextQuestionClient, times(3))
                .getNextQuestion(any());
    }

    @Test
    void shouldFollowAiSelectedMainQuestion() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenReturn(
                nextMainResponse(
                        THIRD_QUESTION_ID,
                        THIRD_QUESTION
                )
        );

        var response =
                submitMainAnswer(
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                );

        assertEquals(
                THIRD_QUESTION_ID,
                response.currentQuestion().questionId()
        );

        assertEquals(
                THIRD_QUESTION_ID,
                questionsDocument.getCurrentQuestionId()
        );

        assertEquals(1, response.answeredQuestions());

        assertFalse(response.allQuestionsAnswered());
    }

    @Test
    void shouldCompleteQuestionExecutionWhenAiReturnsNoQuestion() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenReturn(
                new NextQuestionResponse(
                        null,
                        null,
                        false,
                        null
                )
        );

        var response =
                submitMainAnswer(
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                );

        assertTrue(
                response.allQuestionsAnswered()
        );

        assertTrue(
                questionsDocument
                        .isQuestionExecutionCompleted()
        );

        assertNull(
                questionsDocument.getCurrentQuestionId()
        );

        assertNull(
                response.currentQuestion()
        );

        assertEquals(3, response.totalQuestions());

        assertEquals(1, response.answeredQuestions());

        assertFalse(
                response.nextQuestionDecisionPending()
        );
    }

    @Test
    void shouldRestorePendingFollowUpAfterRefresh() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenReturn(
                followUpResponse("Can you elaborate?")
        );

        var original =
                submitMainAnswer(
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                );

        var refreshed =
                interviewQuestionService.getCurrentQuestion(
                        CANDIDATE_ID,
                        SESSION_ID
                );

        assertEquals(
                original.currentQuestion(),
                refreshed.currentQuestion()
        );

        verify(nextQuestionClient, times(1))
                .getNextQuestion(any());
    }

    @Test
    void shouldNotApplyDuplicateAnswerToNewFollowUp() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenReturn(
                followUpResponse("First follow-up"),
                followUpResponse("Second follow-up")
        );

        var first =
                submitMainAnswer(
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                );

        var request =
                new InterviewAnswerRequestDto(

                        FIRST_QUESTION_ID,

                        "First follow-up answer",

                        first.currentQuestion().answerToken()
                );

        var second =
                interviewQuestionService.submitAnswer(
                        CANDIDATE_ID,
                        SESSION_ID,
                        request
                );

        var duplicate =
                interviewQuestionService.submitAnswer(
                        CANDIDATE_ID,
                        SESSION_ID,
                        request
                );

        assertEquals(
                second.currentQuestion(),
                duplicate.currentQuestion()
        );

        assertNull(
                persistedAnswers.get(
                                FIRST_QUESTION_ID
                        )
                        .getFollowUps()
                        .getLast()
                        .getAnswerText()
        );

        verify(nextQuestionClient, times(2))
                .getNextQuestion(any());
    }

    @Test
    void shouldRejectChangedPreviouslySubmittedAnswer() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenReturn(
                followUpResponse("Can you elaborate?")
        );

        submitMainAnswer(
                FIRST_QUESTION_ID,
                MAIN_ANSWER
        );

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> submitMainAnswer(
                                FIRST_QUESTION_ID,
                                "A different main answer"
                        )
                );

        assertEquals(
                InterviewSessionException.Code
                        .ANSWER_ALREADY_SUBMITTED,
                exception.getCode()
        );

        verify(nextQuestionClient, times(1))
                .getNextQuestion(any());
    }

    @Test
    void shouldRetainAnswerWhenAiFailsAndAllowExplicitRetry() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenThrow(
                new InterviewSessionException(
                        InterviewSessionException.Code
                                .SERVICE_UNAVAILABLE,
                        "AI service unavailable"
                )
        ).thenReturn(
                nextMainResponse(
                        SECOND_QUESTION_ID,
                        SECOND_QUESTION
                )
        );

        assertThrows(
                InterviewSessionException.class,
                () -> submitMainAnswer(
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                )
        );

        assertEquals(
                MAIN_ANSWER,
                persistedAnswers.get(
                        FIRST_QUESTION_ID
                ).getAnswerText()
        );

        var pending =
                interviewQuestionService.getCurrentQuestion(
                        CANDIDATE_ID,
                        SESSION_ID
                );

        assertTrue(
                pending.nextQuestionDecisionPending()
        );

        var retried =
                interviewQuestionService.submitAnswer(
                        CANDIDATE_ID,
                        SESSION_ID,
                        new InterviewAnswerRequestDto(

                                FIRST_QUESTION_ID,

                                null,

                                pending.currentQuestion()
                                        .answerToken()
                        )
                );

        assertEquals(
                SECOND_QUESTION_ID,
                retried.currentQuestion().questionId()
        );

        verify(nextQuestionClient, times(2))
                .getNextQuestion(
                        new NextQuestionRequest(
                                SESSION_ID,
                                FIRST_QUESTION_ID,
                                MAIN_ANSWER
                        )
                );

        verify(interviewAnswerRepository, times(1))
                .insert(any(InterviewAnswerDocument.class));
    }

    @Test
    void shouldRejectUnknownAiNextQuestion() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenReturn(
                nextMainResponse(
                        new ObjectId().toHexString(),
                        "Unknown question"
                )
        );

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> submitMainAnswer(
                                FIRST_QUESTION_ID,
                                MAIN_ANSWER
                        )
                );

        assertEquals(
                InterviewSessionException.Code
                        .NEXT_QUESTION_REQUEST_FAILED,
                exception.getCode()
        );

        assertEquals(
                FIRST_QUESTION_ID,
                questionsDocument.getCurrentQuestionId()
        );

        assertFalse(
                questionsDocument
                        .isQuestionExecutionCompleted()
        );
    }

    @Test
    void shouldRejectAnswerForNonActiveQuestion() {

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> submitMainAnswer(
                                SECOND_QUESTION_ID,
                                "Skipped question answer"
                        )
                );

        assertEquals(
                InterviewSessionException.Code
                        .QUESTION_OUT_OF_SEQUENCE,
                exception.getCode()
        );

        verifyNoInteractions(nextQuestionClient);

        assertTrue(persistedAnswers.isEmpty());
    }

    @Test
    void shouldRejectNewQuestionAnswerWithoutText() {

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> submitMainAnswer(
                                FIRST_QUESTION_ID,
                                null
                        )
                );

        assertEquals(
                InterviewSessionException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(nextQuestionClient);
    }

    @Test
    void shouldRejectConcurrentDecisionRequest() {

        var answer =
                interviewAnswerMapper.toDocument(

                        session,

                        questionsDocument.getQuestions()
                                .getFirst(),

                        MAIN_ANSWER,

                        Instant.now()
                );

        answer.setVersion(0L);

        answer.setDecisionAttemptId(
                UUID.randomUUID()
        );

        persistedAnswers.put(
                FIRST_QUESTION_ID,
                answer
        );

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> submitMainAnswer(
                                FIRST_QUESTION_ID,
                                MAIN_ANSWER
                        )
                );

        assertEquals(
                InterviewSessionException.Code
                        .NEXT_QUESTION_DECISION_IN_PROGRESS,
                exception.getCode()
        );

        verifyNoInteractions(nextQuestionClient);
    }

    @Test
    void shouldRejectAiDecisionAfterInterviewTermination() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenAnswer(invocation -> {

            session = createSession(
                    InterviewStatus.TERMINATED
            );

            return followUpResponse(
                    "Can you elaborate?"
            );
        });

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> submitMainAnswer(
                                FIRST_QUESTION_ID,
                                MAIN_ANSWER
                        )
                );

        assertEquals(
                InterviewSessionException.Code
                        .INVALID_SESSION_STATUS,
                exception.getCode()
        );

        assertTrue(
                persistedAnswers.get(
                                FIRST_QUESTION_ID
                        )
                        .getFollowUps()
                        .isEmpty()
        );

        assertEquals(
                FIRST_QUESTION_ID,
                questionsDocument.getCurrentQuestionId()
        );
    }

    private NextQuestionResponse followUpResponse(
            String question
    ) {

        return new NextQuestionResponse(

                null,

                FIRST_QUESTION_ID,

                true,

                question
        );
    }

    private NextQuestionResponse nextMainResponse(
            String questionId,
            String question
    ) {

        return new NextQuestionResponse(

                questionId,

                null,

                false,

                question
        );
    }

    private org.welhire.b2c.interview.internal.web.dto
            .InterviewProgressResponseDto submitMainAnswer(
            String questionId,
            String answer
    ) {

        return interviewQuestionService.submitAnswer(

                CANDIDATE_ID,

                SESSION_ID,

                new InterviewAnswerRequestDto(

                        questionId,

                        answer,

                        AnswerSubmissionToken.mainQuestion(
                                questionId
                        )
                )
        );
    }

    private InterviewQuestionsDocument createQuestionsDocument() {

        var document =
                new InterviewQuestionsDocument();

        document.setInterviewSessionId(SESSION_ID);

        document.setCandidateId(CANDIDATE_ID);

        document.setInterviewType(
                InterviewType.ROLE_BASED
        );

        document.setCurrentQuestionId(
                FIRST_QUESTION_ID
        );

        document.setQuestionExecutionCompleted(false);

        document.setVersion(0L);

        document.setCreatedAt(Instant.now());

        document.setQuestions(
                List.of(
                        createQuestion(
                                FIRST_QUESTION_ID,
                                1,
                                FIRST_QUESTION
                        ),
                        createQuestion(
                                SECOND_QUESTION_ID,
                                2,
                                SECOND_QUESTION
                        ),
                        createQuestion(
                                THIRD_QUESTION_ID,
                                3,
                                THIRD_QUESTION
                        )
                )
        );

        return document;
    }

    private InterviewQuestionsDocument.Question createQuestion(
            String questionId,
            int sequence,
            String questionText
    ) {

        var question =
                new InterviewQuestionsDocument.Question();

        question.setQuestionId(questionId);

        question.setSequenceNumber(sequence);

        question.setCategory(
                QuestionCategory.TECHNICAL_SKILL
        );

        question.setQuestion(questionText);

        question.setSkills(
                List.of("Java")
        );

        question.setKeyCriterionChecklist(
                List.of("Technical understanding")
        );

        return question;
    }

    private InterviewSession createSession(
            InterviewStatus status
    ) {

        Instant now = Instant.now();

        return new InterviewSession(

                SESSION_ID,

                CANDIDATE_ID,

                CV_ID,

                null,

                InterviewType.ROLE_BASED,

                "Java Developer",

                3,

                5,

                List.of("Java", "Spring Boot"),

                status,

                3,

                now.minusSeconds(600),

                now,

                now.minusSeconds(500),

                null,

                status == InterviewStatus.TERMINATED
                        ? now
                        : null,

                null,

                null,

                null,

                null,

                null,

                InterviewEvaluationStatus.NOT_STARTED,

                null
        );
    }

    @Test
    void shouldMoveStartedInterviewToInProgress() {

        session = createSession(
                InterviewStatus.STARTED
        );

        when(
                interviewSessionRepository.markInProgress(
                        eq(SESSION_ID),
                        eq(CANDIDATE_ID),
                        any(Instant.class)
                )
        ).thenAnswer(invocation -> {

            session = createSession(
                    InterviewStatus.IN_PROGRESS
            );

            return 1;
        });

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenReturn(
                followUpResponse("Can you elaborate?")
        );

        var response =
                submitMainAnswer(
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                );

        assertEquals(
                InterviewStatus.IN_PROGRESS,
                response.status()
        );

        verify(interviewSessionRepository)
                .markInProgress(
                        eq(SESSION_ID),
                        eq(CANDIDATE_ID),
                        any(Instant.class)
                );
    }

    @Test
    void shouldRecoverStartedStatusWhenAnswerAlreadyExists() {

        session = createSession(
                InterviewStatus.STARTED
        );

        var answer =
                interviewAnswerMapper.toDocument(

                        session,

                        questionsDocument.getQuestions()
                                .getFirst(),

                        MAIN_ANSWER,

                        Instant.now()
                );

        answer.setVersion(0L);

        persistedAnswers.put(
                FIRST_QUESTION_ID,
                answer
        );

        when(
                interviewSessionRepository.markInProgress(
                        eq(SESSION_ID),
                        eq(CANDIDATE_ID),
                        any(Instant.class)
                )
        ).thenAnswer(invocation -> {

            session = createSession(
                    InterviewStatus.IN_PROGRESS
            );

            return 1;
        });

        var response =
                interviewQuestionService.getCurrentQuestion(
                        CANDIDATE_ID,
                        SESSION_ID
                );

        assertEquals(
                InterviewStatus.IN_PROGRESS,
                response.status()
        );

        assertTrue(
                response.nextQuestionDecisionPending()
        );

        verifyNoInteractions(nextQuestionClient);
    }

    @Test
    void shouldRejectInterviewNotOwnedByCandidate() {

        String anotherCandidateId =
                new ObjectId().toHexString();

        when(
                interviewSessionRepository
                        .findByInterviewSessionIdAndCandidateIdForUpdate(
                                SESSION_ID,
                                anotherCandidateId
                        )
        ).thenReturn(Optional.empty());

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> interviewQuestionService
                                .getCurrentQuestion(
                                        anotherCandidateId,
                                        SESSION_ID
                                )
                );

        assertEquals(
                InterviewSessionException.Code
                        .INTERVIEW_SESSION_NOT_FOUND,
                exception.getCode()
        );

        verifyNoInteractions(nextQuestionClient);
    }

    @Test
    void shouldCompleteQuestionExecutionAfterFinalFollowUp() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenReturn(

                followUpResponse(
                        "Can you provide an example?"
                ),

                new NextQuestionResponse(
                        null,
                        null,
                        false,
                        null
                )
        );

        var followUp =
                submitMainAnswer(
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                );

        assertFalse(
                followUp.allQuestionsAnswered()
        );

        assertTrue(
                followUp.currentQuestion().followUp()
        );

        var completed =
                interviewQuestionService.submitAnswer(

                        CANDIDATE_ID,

                        SESSION_ID,

                        new InterviewAnswerRequestDto(

                                FIRST_QUESTION_ID,

                                "Here is a practical example.",

                                followUp.currentQuestion()
                                        .answerToken()
                        )
                );

        assertTrue(
                completed.allQuestionsAnswered()
        );

        assertNull(
                completed.currentQuestion()
        );

        assertFalse(
                completed.nextQuestionDecisionPending()
        );

        assertTrue(
                questionsDocument
                        .isQuestionExecutionCompleted()
        );

        assertNull(
                questionsDocument.getCurrentQuestionId()
        );

        assertEquals(
                1,
                completed.answeredQuestions()
        );

        verify(nextQuestionClient, times(2))
                .getNextQuestion(any());

        verify(interviewSessionRepository, never())
                .markCompleted(
                        any(),
                        any(),
                        any()
                );
    }

    @Test
    void shouldRejectAiSelectingAlreadyAnsweredQuestion() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenReturn(

                nextMainResponse(
                        SECOND_QUESTION_ID,
                        SECOND_QUESTION
                ),

                nextMainResponse(
                        FIRST_QUESTION_ID,
                        FIRST_QUESTION
                )
        );

        var next =
                submitMainAnswer(
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                );

        assertEquals(
                SECOND_QUESTION_ID,
                next.currentQuestion().questionId()
        );

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> submitMainAnswer(
                                SECOND_QUESTION_ID,
                                "Answer to second question"
                        )
                );

        assertEquals(
                InterviewSessionException.Code
                        .NEXT_QUESTION_REQUEST_FAILED,
                exception.getCode()
        );

        assertEquals(
                SECOND_QUESTION_ID,
                questionsDocument.getCurrentQuestionId()
        );

        assertFalse(
                questionsDocument
                        .isQuestionExecutionCompleted()
        );
    }

    @Test
    void shouldRetainFollowUpAnswerWhenAiDecisionFails() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenReturn(

                followUpResponse(
                        "Can you provide an example?"
                )

        ).thenThrow(

                new InterviewSessionException(
                        InterviewSessionException.Code
                                .SERVICE_UNAVAILABLE,
                        "AI service unavailable"
                )
        );

        var followUp =
                submitMainAnswer(
                        FIRST_QUESTION_ID,
                        MAIN_ANSWER
                );

        assertThrows(

                InterviewSessionException.class,

                () -> interviewQuestionService.submitAnswer(

                        CANDIDATE_ID,

                        SESSION_ID,

                        new InterviewAnswerRequestDto(

                                FIRST_QUESTION_ID,

                                "This is my follow-up answer.",

                                followUp.currentQuestion()
                                        .answerToken()
                        )
                )
        );

        var storedAnswer =
                persistedAnswers.get(
                        FIRST_QUESTION_ID
                );

        assertEquals(

                "This is my follow-up answer.",

                storedAnswer.getFollowUps()
                        .getLast()
                        .getAnswerText()
        );

        assertNotNull(
                storedAnswer.getFollowUps()
                        .getLast()
                        .getSubmittedAt()
        );

        var progress =
                interviewQuestionService.getCurrentQuestion(
                        CANDIDATE_ID,
                        SESSION_ID
                );

        assertTrue(
                progress.nextQuestionDecisionPending()
        );

        assertFalse(
                progress.allQuestionsAnswered()
        );

        assertEquals(

                followUp.currentQuestion().answerToken(),

                progress.currentQuestion().answerToken()
        );

        verify(nextQuestionClient, times(2))
                .getNextQuestion(any());
    }

    @Test
    void shouldCommitAnswerBeforeInvokingAi() {

        when(
                nextQuestionClient.getNextQuestion(any())
        ).thenReturn(
                followUpResponse(
                        "Can you elaborate?"
                )
        );

        submitMainAnswer(
                FIRST_QUESTION_ID,
                MAIN_ANSWER
        );

        var ordered = inOrder(

                transactionManager,

                interviewAnswerRepository,

                nextQuestionClient
        );

        ordered.verify(transactionManager)
                .getTransaction(any());

        ordered.verify(interviewAnswerRepository)
                .insert(
                        any(InterviewAnswerDocument.class)
                );

        ordered.verify(transactionManager)
                .commit(any());

        ordered.verify(nextQuestionClient)
                .getNextQuestion(
                        any(NextQuestionRequest.class)
                );

        ordered.verify(transactionManager)
                .getTransaction(any());

        ordered.verify(interviewAnswerRepository)
                .save(
                        any(InterviewAnswerDocument.class)
                );

        ordered.verify(transactionManager)
                .commit(any());
    }

    @Test
    void shouldPersistEmptyMainAnswerAndAdvanceToNextQuestion() {

        when(nextQuestionClient.getNextQuestion(any()))
                .thenReturn(
                        nextMainResponse(
                                SECOND_QUESTION_ID,
                                SECOND_QUESTION
                        )
                );

        var response = submitMainAnswer(
                FIRST_QUESTION_ID,
                ""
        );

        var storedAnswer =
                persistedAnswers.get(FIRST_QUESTION_ID);

        assertNotNull(storedAnswer);
        assertEquals("", storedAnswer.getAnswerText());
        assertNotNull(storedAnswer.getSubmittedAt());

        assertEquals(
                SECOND_QUESTION_ID,
                response.currentQuestion().questionId()
        );

        assertEquals(1, response.answeredQuestions());
        assertFalse(response.nextQuestionDecisionPending());

        verify(interviewAnswerRepository)
                .insert(any(InterviewAnswerDocument.class));

        verify(nextQuestionClient).getNextQuestion(
                new NextQuestionRequest(
                        SESSION_ID,
                        FIRST_QUESTION_ID,
                        ""
                )
        );
    }

    @Test
    void shouldNormalizeWhitespaceOnlyAnswerToEmptyString() {

        when(nextQuestionClient.getNextQuestion(any()))
                .thenReturn(
                        nextMainResponse(
                                SECOND_QUESTION_ID,
                                SECOND_QUESTION
                        )
                );

        submitMainAnswer(
                FIRST_QUESTION_ID,
                "   \n\t  "
        );

        var storedAnswer =
                persistedAnswers.get(FIRST_QUESTION_ID);

        assertEquals("", storedAnswer.getAnswerText());
        assertNotNull(storedAnswer.getSubmittedAt());

        verify(nextQuestionClient).getNextQuestion(
                new NextQuestionRequest(
                        SESSION_ID,
                        FIRST_QUESTION_ID,
                        ""
                )
        );
    }

    @Test
    void shouldPersistEmptyFollowUpAnswer() {

        when(nextQuestionClient.getNextQuestion(any()))
                .thenReturn(
                        followUpResponse("Can you elaborate?"),
                        nextMainResponse(
                                SECOND_QUESTION_ID,
                                SECOND_QUESTION
                        )
                );

        var first = submitMainAnswer(
                FIRST_QUESTION_ID,
                MAIN_ANSWER
        );

        var response =
                interviewQuestionService.submitAnswer(
                        CANDIDATE_ID,
                        SESSION_ID,
                        new InterviewAnswerRequestDto(
                                FIRST_QUESTION_ID,
                                "",
                                first.currentQuestion()
                                        .answerToken()
                        )
                );

        var storedAnswer =
                persistedAnswers.get(FIRST_QUESTION_ID);

        var followUp = storedAnswer.getFollowUps().getFirst();

        assertEquals(MAIN_ANSWER, storedAnswer.getAnswerText());
        assertEquals("", followUp.getAnswerText());
        assertNotNull(followUp.getSubmittedAt());

        assertEquals(
                SECOND_QUESTION_ID,
                response.currentQuestion().questionId()
        );

        assertEquals(1, response.answeredQuestions());

        verify(nextQuestionClient).getNextQuestion(
                new NextQuestionRequest(
                        SESSION_ID,
                        FIRST_QUESTION_ID,
                        ""
                )
        );
    }

    @Test
    void shouldHandleDuplicateEmptyAnswerSubmission() {

        when(nextQuestionClient.getNextQuestion(any()))
                .thenReturn(
                        nextMainResponse(
                                SECOND_QUESTION_ID,
                                SECOND_QUESTION
                        )
                );

        var original = submitMainAnswer(
                FIRST_QUESTION_ID,
                ""
        );

        var duplicate = submitMainAnswer(
                FIRST_QUESTION_ID,
                ""
        );

        assertEquals(
                original.currentQuestion(),
                duplicate.currentQuestion()
        );

        assertEquals(
                original.answeredQuestions(),
                duplicate.answeredQuestions()
        );

        assertEquals(1, persistedAnswers.size());

        assertEquals(
                "",
                persistedAnswers.get(FIRST_QUESTION_ID)
                        .getAnswerText()
        );

        verify(nextQuestionClient, times(1))
                .getNextQuestion(any());

        verify(interviewAnswerRepository, times(1))
                .insert(any(InterviewAnswerDocument.class));
    }

    @Test
    void shouldRejectChangedPreviouslySubmittedEmptyAnswer() {

        when(nextQuestionClient.getNextQuestion(any()))
                .thenReturn(
                        nextMainResponse(
                                SECOND_QUESTION_ID,
                                SECOND_QUESTION
                        )
                );

        submitMainAnswer(
                FIRST_QUESTION_ID,
                ""
        );

        var exception = assertThrows(
                InterviewSessionException.class,
                () -> submitMainAnswer(
                        FIRST_QUESTION_ID,
                        "A different answer"
                )
        );

        assertEquals(
                InterviewSessionException.Code
                        .ANSWER_ALREADY_SUBMITTED,
                exception.getCode()
        );

        assertEquals(
                "",
                persistedAnswers.get(FIRST_QUESTION_ID)
                        .getAnswerText()
        );

        verify(nextQuestionClient, times(1))
                .getNextQuestion(any());
    }

    @Test
    void shouldRetainEmptyAnswerWhenAiFailsAndAllowExplicitRetry() {

        when(nextQuestionClient.getNextQuestion(any()))
                .thenThrow(
                        new InterviewSessionException(
                                InterviewSessionException.Code
                                        .SERVICE_UNAVAILABLE,
                                "AI service unavailable"
                        )
                )
                .thenReturn(
                        nextMainResponse(
                                SECOND_QUESTION_ID,
                                SECOND_QUESTION
                        )
                );

        assertThrows(
                InterviewSessionException.class,
                () -> submitMainAnswer(
                        FIRST_QUESTION_ID,
                        ""
                )
        );

        var storedAnswer =
                persistedAnswers.get(FIRST_QUESTION_ID);

        assertNotNull(storedAnswer);
        assertEquals("", storedAnswer.getAnswerText());
        assertNotNull(storedAnswer.getSubmittedAt());
        assertNull(storedAnswer.getDecisionAttemptId());

        var pending =
                interviewQuestionService.getCurrentQuestion(
                        CANDIDATE_ID,
                        SESSION_ID
                );

        assertTrue(pending.nextQuestionDecisionPending());
        assertFalse(pending.allQuestionsAnswered());

        var retried =
                interviewQuestionService.submitAnswer(
                        CANDIDATE_ID,
                        SESSION_ID,
                        new InterviewAnswerRequestDto(
                                FIRST_QUESTION_ID,
                                null,
                                pending.currentQuestion()
                                        .answerToken()
                        )
                );

        assertEquals(
                SECOND_QUESTION_ID,
                retried.currentQuestion().questionId()
        );

        assertFalse(retried.nextQuestionDecisionPending());

        verify(nextQuestionClient, times(2))
                .getNextQuestion(
                        new NextQuestionRequest(
                                SESSION_ID,
                                FIRST_QUESTION_ID,
                                ""
                        )
                );

        verify(interviewAnswerRepository, times(1))
                .insert(any(InterviewAnswerDocument.class));
    }

    @Test
    void shouldCompleteQuestionExecutionWithAllEmptyAnswers() {

        when(nextQuestionClient.getNextQuestion(any()))
                .thenReturn(
                        nextMainResponse(
                                SECOND_QUESTION_ID,
                                SECOND_QUESTION
                        ),
                        nextMainResponse(
                                THIRD_QUESTION_ID,
                                THIRD_QUESTION
                        ),
                        new NextQuestionResponse(
                                null,
                                null,
                                false,
                                null
                        )
                );

        submitMainAnswer(FIRST_QUESTION_ID, "");
        submitMainAnswer(SECOND_QUESTION_ID, "");

        var response =
                submitMainAnswer(THIRD_QUESTION_ID, "");

        assertTrue(response.allQuestionsAnswered());
        assertNull(response.currentQuestion());
        assertFalse(response.nextQuestionDecisionPending());

        assertEquals(3, response.answeredQuestions());
        assertEquals(3, persistedAnswers.size());

        assertTrue(
                persistedAnswers.values()
                        .stream()
                        .allMatch(answer ->
                                "".equals(answer.getAnswerText())
                                        && answer.getSubmittedAt() != null
                        )
        );

        assertTrue(
                questionsDocument.isQuestionExecutionCompleted()
        );

        verify(nextQuestionClient, times(3))
                .getNextQuestion(any());
    }
}