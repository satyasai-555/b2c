package org.welhire.b2c.interview.internal.service;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.mapper.InterviewSessionMapper;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.web.dto.InterviewProgressResponseDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewSessionResponseDto;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewLifecycleServiceTest {

    private static final String CANDIDATE_ID = new ObjectId().toHexString();

    private static final String INTERVIEW_SESSION_ID = new ObjectId().toHexString();

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final Instant CREATED_AT =
            Instant.parse("2026-11-27T10:30:00Z");

    private static final Instant STARTED_AT =
            Instant.parse("2026-11-27T10:31:00Z");

    private static final Instant ENDED_AT =
            Instant.parse("2026-11-27T10:45:00Z");

    @Mock
    private InterviewSessionRepository interviewSessionRepository;

    @Mock
    private InterviewQuestionService interviewQuestionService;

    private final InterviewSessionMapper interviewSessionMapper =
            Mappers.getMapper(InterviewSessionMapper.class);

    private InterviewLifecycleService interviewLifecycleService;

    @BeforeEach
    void setUp() {

        interviewLifecycleService =
                new InterviewLifecycleService(
                        interviewSessionRepository,
                        interviewQuestionService,
                        interviewSessionMapper
                );
    }

    // ---------------------------------------------------------
    // Interview completion
    // ---------------------------------------------------------

    @Test
    void shouldCompleteInterviewWhenAllQuestionsAreAnswered() {

        stubLockedSession(InterviewStatus.IN_PROGRESS);

        stubProgress(2);

        stubCompletedTransition();

        InterviewSessionResponseDto response =
                completeSession();

        assertEquals(
                InterviewStatus.COMPLETED,
                response.status()
        );

        assertEquals(ENDED_AT, response.completedAt());

        assertNull(response.terminatedAt());

        verify(interviewSessionRepository)
                .markCompleted(
                        eq(INTERVIEW_SESSION_ID),
                        eq(CANDIDATE_ID),
                        any(Instant.class)
                );

        verify(interviewQuestionService)
                .getCurrentQuestion(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID
                );
    }

    @Test
    void shouldCompleteInterviewAfterProgressRecovery() {

        stubLockedSession(InterviewStatus.STARTED);

        // Question service has recovered the status
        // using previously persisted answers.
        stubProgress(2);

        stubCompletedTransition();

        InterviewSessionResponseDto response =
                completeSession();

        assertEquals(
                InterviewStatus.COMPLETED,
                response.status()
        );
    }

    @Test
    void shouldRejectCompletionWhenQuestionsAreUnanswered() {

        stubLockedSession(InterviewStatus.IN_PROGRESS);

        stubProgress(1);

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                this::completeSession
        );

        assertEquals(
                InterviewSessionException.Code
                        .INTERVIEW_ANSWERS_INCOMPLETE,
                exception.getCode()
        );

        verifyNoLifecycleUpdate();
    }

    @ParameterizedTest
    @EnumSource(
            value = InterviewStatus.class,
            names = {
                    "CONFIGURED",
                    "STARTING",
                    "START_FAILED",
                    "TERMINATED"
            }
    )
    void shouldRejectCompletionForInvalidStatus(
            InterviewStatus status
    ) {

        stubLockedSession(status);

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                this::completeSession
        );

        assertEquals(
                InterviewSessionException.Code.INVALID_SESSION_STATUS,
                exception.getCode()
        );

        verifyNoLifecycleUpdate();

        verifyNoInteractions(interviewQuestionService);
    }

    @Test
    void shouldReturnExistingCompletedSession() {

        stubLockedSession(InterviewStatus.COMPLETED);

        InterviewSessionResponseDto response =
                completeSession();

        assertEquals(
                InterviewStatus.COMPLETED,
                response.status()
        );

        assertEquals(ENDED_AT, response.completedAt());

        verifyNoLifecycleUpdate();

        verifyNoInteractions(interviewQuestionService);
    }

    // ---------------------------------------------------------
    // Interview termination
    // ---------------------------------------------------------

    @ParameterizedTest
    @EnumSource(
            value = InterviewStatus.class,
            names = {
                    "CONFIGURED",
                    "START_FAILED",
                    "STARTED",
                    "IN_PROGRESS"
            }
    )
    void shouldTerminateEligibleInterview(
            InterviewStatus status
    ) {

        InterviewSession originalSession =
                createSession(status);

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateIdForUpdate(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.of(originalSession));

        InterviewSession terminatedSession =
                new InterviewSession(
                        originalSession.interviewSessionId(),
                        originalSession.candidateId(),
                        originalSession.cvId(),
                        originalSession.jdId(),
                        originalSession.interviewType(),
                        originalSession.targetRole(),
                        originalSession.minExperience(),
                        originalSession.maxExperience(),
                        originalSession.selectedSkills(),
                        InterviewStatus.TERMINATED,
                        originalSession.totalQuestions(),
                        originalSession.createdAt(),
                        ENDED_AT,
                        originalSession.startedAt(),
                        null,
                        ENDED_AT,
                        null,
                        null,
                        null,
                        null,
                        null,
                        InterviewEvaluationStatus.NOT_STARTED,
                        null
                );

        when(interviewSessionRepository.markTerminated(
                eq(INTERVIEW_SESSION_ID),
                eq(CANDIDATE_ID),
                any(Instant.class)
        )).thenReturn(1);

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.of(terminatedSession));

        InterviewSessionResponseDto response =
                terminateSession();

        assertEquals(
                InterviewStatus.TERMINATED,
                response.status()
        );

        assertEquals(ENDED_AT, response.terminatedAt());

        assertNull(response.completedAt());

        assertEquals(
                originalSession.totalQuestions(),
                response.totalQuestions()
        );

        assertEquals(
                originalSession.startedAt(),
                response.startedAt()
        );

        verify(interviewSessionRepository)
                .markTerminated(
                        eq(INTERVIEW_SESSION_ID),
                        eq(CANDIDATE_ID),
                        any(Instant.class)
                );

        verifyNoInteractions(interviewQuestionService);
    }

    @Test
    void shouldReturnExistingTerminatedSession() {

        stubLockedSession(InterviewStatus.TERMINATED);

        InterviewSessionResponseDto response =
                terminateSession();

        assertEquals(
                InterviewStatus.TERMINATED,
                response.status()
        );

        assertEquals(ENDED_AT, response.terminatedAt());

        verifyNoLifecycleUpdate();

        verifyNoInteractions(interviewQuestionService);
    }

    @ParameterizedTest
    @EnumSource(
            value = InterviewStatus.class,
            names = {
                    "COMPLETED",
                    "STARTING"
            }
    )
    void shouldRejectTerminationForInvalidStatus(
            InterviewStatus status
    ) {

        stubLockedSession(status);

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                this::terminateSession
        );

        assertEquals(
                InterviewSessionException.Code.INVALID_SESSION_STATUS,
                exception.getCode()
        );

        verifyNoLifecycleUpdate();

        verifyNoInteractions(interviewQuestionService);
    }

    // ---------------------------------------------------------
    // Candidate and session validation
    // ---------------------------------------------------------

    @Test
    void shouldRejectSessionNotOwnedByCandidate() {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateIdForUpdate(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.empty());

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                this::completeSession
        );

        assertEquals(
                InterviewSessionException.Code
                        .INTERVIEW_SESSION_NOT_FOUND,
                exception.getCode()
        );

        verifyNoLifecycleUpdate();

        verifyNoInteractions(interviewQuestionService);
    }

    @Test
    void shouldRejectMissingCandidateId() {

        assertThrows(
                AccessDeniedException.class,
                () -> interviewLifecycleService.completeSession(
                        null,
                        INTERVIEW_SESSION_ID
                )
        );

        verifyNoInteractions(
                interviewSessionRepository,
                interviewQuestionService
        );
    }

    @Test
    void shouldRejectMissingSessionId() {

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewLifecycleService.terminateSession(
                        CANDIDATE_ID,
                        null
                )
        );

        assertEquals(
                InterviewSessionException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(
                interviewSessionRepository,
                interviewQuestionService
        );
    }

    // ---------------------------------------------------------
    // Persistence failures
    // ---------------------------------------------------------

    @Test
    void shouldHandleCompletionDatabaseFailure() {

        stubLockedSession(InterviewStatus.IN_PROGRESS);

        stubProgress(2);

        when(interviewSessionRepository.markCompleted(
                eq(INTERVIEW_SESSION_ID),
                eq(CANDIDATE_ID),
                any(Instant.class)
        )).thenThrow(
                new DataAccessResourceFailureException(
                        "Database unavailable"
                )
        );

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                this::completeSession
        );

        assertEquals(
                InterviewSessionException.Code.PERSISTENCE_FAILED,
                exception.getCode()
        );
    }

    @Test
    void shouldRejectZeroRowsUpdatedDuringTermination() {

        stubLockedSession(InterviewStatus.IN_PROGRESS);

        when(interviewSessionRepository.markTerminated(
                eq(INTERVIEW_SESSION_ID),
                eq(CANDIDATE_ID),
                any(Instant.class)
        )).thenReturn(0);

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                this::terminateSession
        );

        assertEquals(
                InterviewSessionException.Code.PERSISTENCE_FAILED,
                exception.getCode()
        );

        verifyNoInteractions(interviewQuestionService);
    }

    // ---------------------------------------------------------
    // Common test fixtures
    // ---------------------------------------------------------

    private InterviewSessionResponseDto completeSession() {

        return interviewLifecycleService.completeSession(
                CANDIDATE_ID,
                INTERVIEW_SESSION_ID
        );
    }

    private InterviewSessionResponseDto terminateSession() {

        return interviewLifecycleService.terminateSession(
                CANDIDATE_ID,
                INTERVIEW_SESSION_ID
        );
    }

    private void stubLockedSession(InterviewStatus status) {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateIdForUpdate(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(
                Optional.of(createSession(status))
        );
    }

    private void stubProgress(int answeredQuestions) {

        when(interviewQuestionService.getCurrentQuestion(
                CANDIDATE_ID,
                INTERVIEW_SESSION_ID
        )).thenReturn(
                new InterviewProgressResponseDto(
                        INTERVIEW_SESSION_ID,
                        InterviewStatus.IN_PROGRESS,
                        2,
                        answeredQuestions,
                        answeredQuestions == 2,
                        null,
                        false
                )
        );
    }

    private void stubCompletedTransition() {

        when(interviewSessionRepository.markCompleted(
                eq(INTERVIEW_SESSION_ID),
                eq(CANDIDATE_ID),
                any(Instant.class)
        )).thenReturn(1);

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(
                Optional.of(
                        createSession(InterviewStatus.COMPLETED)
                )
        );
    }

    private void verifyNoLifecycleUpdate() {

        verify(interviewSessionRepository, never())
                .markCompleted(
                        any(String.class),
                        any(String.class),
                        any(Instant.class)
                );

        verify(interviewSessionRepository, never())
                .markTerminated(
                        any(String.class),
                        any(String.class),
                        any(Instant.class)
                );
    }

    private InterviewSession createSession(
            InterviewStatus status
    ) {

        boolean started = switch (status) {

            case STARTED,
                 IN_PROGRESS,
                 COMPLETED,
                 TERMINATED -> true;

            default -> false;
        };

        return new InterviewSession(
                INTERVIEW_SESSION_ID,
                CANDIDATE_ID,
                CV_ID,
                null,
                InterviewType.ROLE_BASED,
                "UI Engineer",
                3,
                5,
                List.of("React", "TypeScript"),
                status,
                started ? 2 : null,
                CREATED_AT,
                status == InterviewStatus.COMPLETED
                        || status == InterviewStatus.TERMINATED
                        ? ENDED_AT
                        : CREATED_AT,

                started ? STARTED_AT : null,
                status == InterviewStatus.COMPLETED
                        ? ENDED_AT
                        : null,
                status == InterviewStatus.TERMINATED
                        ? ENDED_AT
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