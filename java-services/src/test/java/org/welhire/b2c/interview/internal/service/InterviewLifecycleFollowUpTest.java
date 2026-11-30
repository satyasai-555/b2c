package org.welhire.b2c.interview.internal.service;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.QuestionCategory;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.mapper.InterviewSessionMapper;
import org.welhire.b2c.interview.internal.model.AnswerSubmissionToken;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.web.dto.InterviewProgressResponseDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewQuestionResponseDto;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewLifecycleFollowUpTest {

    private static final String CANDIDATE_ID =
            new ObjectId().toHexString();

    private static final String SESSION_ID =
            new ObjectId().toHexString();

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final String QUESTION_ID =
            new ObjectId().toHexString();

    private static final int TOTAL_QUESTIONS = 5;

    @Mock
    private InterviewSessionRepository interviewSessionRepository;

    @Mock
    private InterviewQuestionService interviewQuestionService;

    private final InterviewSessionMapper interviewSessionMapper =
            Mappers.getMapper(
                    InterviewSessionMapper.class
            );

    private InterviewLifecycleService interviewLifecycleService;

    private InterviewSession session;

    @BeforeEach
    void setUp() {

        session = createSession(
                InterviewStatus.IN_PROGRESS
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
                interviewSessionRepository
                        .findByInterviewSessionIdAndCandidateId(
                                SESSION_ID,
                                CANDIDATE_ID
                        )
        ).thenAnswer(
                invocation -> Optional.of(session)
        );

        interviewLifecycleService =
                new InterviewLifecycleService(

                        interviewSessionRepository,

                        interviewQuestionService,

                        interviewSessionMapper
                );
    }

    @Test
    void shouldRejectCompletionWhenMainQuestionIsPending() {

        stubProgress(
                false,
                createMainQuestion(),
                false,
                2
        );

        assertIncompleteInterview();
    }

    @Test
    void shouldRejectCompletionWhenFollowUpIsPending() {

        stubProgress(
                false,
                createFollowUpQuestion(),
                false,
                2
        );

        assertIncompleteInterview();
    }

    @Test
    void shouldRejectCompletionWhenAiDecisionIsPending() {

        stubProgress(
                false,
                createFollowUpQuestion(),
                true,
                2
        );

        assertIncompleteInterview();
    }

    @Test
    void shouldRejectInconsistentCompletedExecutionWithCurrentQuestion() {

        stubProgress(
                true,
                createFollowUpQuestion(),
                false,
                2
        );

        assertIncompleteInterview();
    }

    @Test
    void shouldRejectInconsistentCompletedExecutionWithPendingDecision() {

        stubProgress(
                true,
                null,
                true,
                2
        );

        assertIncompleteInterview();
    }

    @Test
    void shouldCompleteInterviewWhenAiFinishesQuestionExecution() {

        /*
         * AI may finish question execution before
         * every originally generated question is asked.
         */
        stubProgress(
                true,
                null,
                false,
                3
        );

        when(
                interviewSessionRepository.markCompleted(
                        eq(SESSION_ID),
                        eq(CANDIDATE_ID),
                        any(Instant.class)
                )
        ).thenAnswer(invocation -> {

            session = createSession(
                    InterviewStatus.COMPLETED
            );

            return 1;
        });

        var response =
                interviewLifecycleService.completeSession(
                        CANDIDATE_ID,
                        SESSION_ID
                );

        assertEquals(
                InterviewStatus.COMPLETED,
                response.status()
        );

        assertNotNull(
                response.completedAt()
        );

        assertNull(
                response.terminatedAt()
        );

        assertEquals(
                TOTAL_QUESTIONS,
                response.totalQuestions()
        );

        var ordered = inOrder(
                interviewQuestionService,
                interviewSessionRepository
        );

        ordered.verify(interviewQuestionService)
                .getCurrentQuestion(
                        CANDIDATE_ID,
                        SESSION_ID
                );

        ordered.verify(interviewSessionRepository)
                .markCompleted(
                        eq(SESSION_ID),
                        eq(CANDIDATE_ID),
                        any(Instant.class)
                );

        verify(interviewSessionRepository, never())
                .markTerminated(
                        any(),
                        any(),
                        any()
                );
    }

    @Test
    void shouldReturnAlreadyCompletedInterview() {

        session = createSession(
                InterviewStatus.COMPLETED
        );

        var response =
                interviewLifecycleService.completeSession(
                        CANDIDATE_ID,
                        SESSION_ID
                );

        assertEquals(
                InterviewStatus.COMPLETED,
                response.status()
        );

        assertNotNull(
                response.completedAt()
        );

        verifyNoInteractions(
                interviewQuestionService
        );

        verify(interviewSessionRepository, never())
                .markCompleted(
                        any(),
                        any(),
                        any()
                );
    }

    @Test
    void shouldTerminateInterviewWithoutWaitingForAiDecision() {

        when(
                interviewSessionRepository.markTerminated(
                        eq(SESSION_ID),
                        eq(CANDIDATE_ID),
                        any(Instant.class)
                )
        ).thenAnswer(invocation -> {

            session = createSession(
                    InterviewStatus.TERMINATED
            );

            return 1;
        });

        var response =
                interviewLifecycleService.terminateSession(
                        CANDIDATE_ID,
                        SESSION_ID
                );

        assertEquals(
                InterviewStatus.TERMINATED,
                response.status()
        );

        assertNotNull(
                response.terminatedAt()
        );

        assertNull(
                response.completedAt()
        );

        /*
         * Termination does not need to wait for
         * question execution or an AI response.
         */
        verifyNoInteractions(
                interviewQuestionService
        );

        verify(interviewSessionRepository, never())
                .markCompleted(
                        any(),
                        any(),
                        any()
                );
    }

    @Test
    void shouldRejectCompletionOfTerminatedInterview() {

        session = createSession(
                InterviewStatus.TERMINATED
        );

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> interviewLifecycleService
                                .completeSession(
                                        CANDIDATE_ID,
                                        SESSION_ID
                                )
                );

        assertEquals(
                InterviewSessionException.Code
                        .INVALID_SESSION_STATUS,
                exception.getCode()
        );

        verifyNoInteractions(
                interviewQuestionService
        );

        verify(interviewSessionRepository, never())
                .markCompleted(
                        any(),
                        any(),
                        any()
                );
    }

    private void assertIncompleteInterview() {

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> interviewLifecycleService
                                .completeSession(
                                        CANDIDATE_ID,
                                        SESSION_ID
                                )
                );

        assertEquals(
                InterviewSessionException.Code
                        .INTERVIEW_ANSWERS_INCOMPLETE,
                exception.getCode()
        );

        verify(interviewQuestionService)
                .getCurrentQuestion(
                        CANDIDATE_ID,
                        SESSION_ID
                );

        verify(interviewSessionRepository, never())
                .markCompleted(
                        any(),
                        any(),
                        any()
                );
    }

    private void stubProgress(
            boolean executionCompleted,
            InterviewQuestionResponseDto currentQuestion,
            boolean decisionPending,
            int answeredQuestions
    ) {

        when(
                interviewQuestionService.getCurrentQuestion(
                        CANDIDATE_ID,
                        SESSION_ID
                )
        ).thenReturn(
                new InterviewProgressResponseDto(

                        SESSION_ID,

                        InterviewStatus.IN_PROGRESS,

                        TOTAL_QUESTIONS,

                        answeredQuestions,

                        executionCompleted,

                        currentQuestion,

                        decisionPending
                )
        );
    }

    private InterviewQuestionResponseDto createMainQuestion() {

        return new InterviewQuestionResponseDto(

                QUESTION_ID,

                3,

                QuestionCategory.TECHNICAL_SKILL,

                "Explain Spring Boot auto-configuration.",

                List.of("Spring Boot"),

                false,

                AnswerSubmissionToken.mainQuestion(
                        QUESTION_ID
                )
        );
    }

    private InterviewQuestionResponseDto createFollowUpQuestion() {

        return new InterviewQuestionResponseDto(

                QUESTION_ID,

                3,

                QuestionCategory.TECHNICAL_SKILL,

                "Can you explain this with an example?",

                List.of("Spring Boot"),

                true,

                AnswerSubmissionToken.followUp(
                        QUESTION_ID,
                        0
                )
        );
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

                TOTAL_QUESTIONS,

                now.minusSeconds(900),

                now,

                now.minusSeconds(800),

                status == InterviewStatus.COMPLETED
                        ? now
                        : null,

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
}