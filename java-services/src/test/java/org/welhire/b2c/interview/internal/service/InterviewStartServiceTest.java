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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.welhire.b2c.cv.ParsedCvLookup;
import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.QuestionCategory;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.client.QuestionGenerationClient;
import org.welhire.b2c.interview.internal.ai.dto.QuestionGenerationResponse;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;
import org.welhire.b2c.interview.internal.mapper.InterviewQuestionsMapper;
import org.welhire.b2c.interview.internal.mapper.InterviewSessionMapper;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.repository.ParsedJdRepository;
import org.welhire.b2c.interview.internal.web.dto.InterviewStartResponseDto;
import org.welhire.b2c.shared.candidate.CandidateResponse;
import org.welhire.b2c.shared.security.CandidateAccess;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewStartServiceTest {

    private static final String CANDIDATE_ID = new ObjectId().toHexString();

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final String JD_ID = new ObjectId().toHexString();

    private static final String INTERVIEW_SESSION_ID = new ObjectId().toHexString();

    private static final Instant CREATED_AT =
            Instant.parse("2026-11-27T10:30:00Z");

    private static final Instant STARTED_AT =
            Instant.parse("2026-11-27T10:31:00Z");

    @Mock
    private InterviewSessionRepository interviewSessionRepository;

    @Mock
    private InterviewQuestionsRepository interviewQuestionsRepository;

    @Mock
    private ParsedJdRepository parsedJdRepository;

    @Mock
    private CandidateAccess candidateAccess;

    @Mock
    private ParsedCvLookup parsedCvLookup;

    @Mock
    private ObjectProvider<QuestionGenerationClient>
            questionGenerationClientProvider;

    @Mock
    private QuestionGenerationClient questionGenerationClient;

    private final InterviewSessionMapper interviewSessionMapper =
            Mappers.getMapper(InterviewSessionMapper.class);

    private final InterviewQuestionsMapper interviewQuestionsMapper =
            Mappers.getMapper(InterviewQuestionsMapper.class);

    private InterviewStartService interviewStartService;

    @BeforeEach
    void setUp() {

        interviewStartService = new InterviewStartService(

                interviewSessionRepository,

                interviewQuestionsRepository,

                parsedJdRepository,

                candidateAccess,

                parsedCvLookup,

                interviewSessionMapper,

                interviewQuestionsMapper,

                questionGenerationClientProvider
        );
    }

    // ---------------------------------------------------------
    // Candidate and session validation
    // ---------------------------------------------------------

    @Test
    void shouldRejectMissingCandidateId() {

        assertThrows(
                AccessDeniedException.class,
                () -> interviewStartService.startSession(
                        null,
                        INTERVIEW_SESSION_ID
                )
        );

        verifyNoInteractions(
                interviewSessionRepository,
                interviewQuestionsRepository,
                parsedJdRepository,
                questionGenerationClientProvider
        );
    }

    @Test
    void shouldRejectMissingInterviewSessionId() {

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewStartService.startSession(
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
                interviewQuestionsRepository,
                parsedJdRepository,
                questionGenerationClientProvider
        );
    }

    @Test
    void shouldRejectSessionNotOwnedByCandidate() {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.empty());

        assertStartFailure(
                InterviewSessionException.Code
                        .INTERVIEW_SESSION_NOT_FOUND
        );

        verifyNoMoreInteractions(interviewSessionRepository);

        verifyNoInteractions(
                interviewQuestionsRepository,
                parsedJdRepository,
                questionGenerationClientProvider
        );
    }

    // ---------------------------------------------------------
    // Configured session validation
    // ---------------------------------------------------------

    @Test
    void shouldRejectStartWhenQuestionGenerationIsUnavailable() {

        InterviewSession session =
                createSession(InterviewStatus.CONFIGURED, null);

        stubSession(session);

        when(questionGenerationClientProvider.getIfAvailable())
                .thenReturn(null);

        assertStartFailure(
                InterviewSessionException.Code.SERVICE_UNAVAILABLE
        );

        verifyNoSessionStart();

        verifyNoInteractions(
                interviewQuestionsRepository,
                parsedJdRepository
        );
    }

    @Test
    void shouldRejectStartWhenCurrentCvHasChanged() {

        InterviewSession session =
                createSession(InterviewStatus.CONFIGURED, null);

        stubSession(session);

        when(questionGenerationClientProvider.getIfAvailable())
                .thenReturn(questionGenerationClient);

        when(candidateAccess.requireCandidate()).thenReturn(candidate(
                CANDIDATE_ID, new ObjectId().toHexString()
        ));

        assertStartFailure(
                InterviewSessionException.Code.INVALID_SESSION_STATUS
        );

        verifyNoSessionStart();
        verifyNoInteractions(parsedCvLookup, interviewQuestionsRepository);
    }

    @Test
    void shouldRejectStartWhenParsedCvIsMissing() {
        stubSession(createSession(InterviewStatus.CONFIGURED, null));
        when(questionGenerationClientProvider.getIfAvailable())
                .thenReturn(questionGenerationClient);
        when(candidateAccess.requireCandidate())
                .thenReturn(candidate(CANDIDATE_ID, CV_ID));
        when(parsedCvLookup.existsParsedCv(CV_ID)).thenReturn(false);

        assertStartFailure(InterviewSessionException.Code.CV_NOT_FOUND);

        verifyNoSessionStart();
        verifyNoInteractions(interviewQuestionsRepository);
    }

    @Test
    void shouldRejectStartWhenResolvedCandidateDiffersFromSessionOwner() {
        stubSession(createSession(InterviewStatus.CONFIGURED, null));
        when(questionGenerationClientProvider.getIfAvailable())
                .thenReturn(questionGenerationClient);
        when(candidateAccess.requireCandidate()).thenReturn(candidate(
                new ObjectId().toHexString(), CV_ID
        ));

        assertStartFailure(
                InterviewSessionException.Code.INTERVIEW_SESSION_NOT_FOUND
        );

        verifyNoSessionStart();
        verifyNoInteractions(parsedCvLookup, interviewQuestionsRepository);
    }

    @Test
    void shouldStartWhenCandidateAndParsedCvMatch() {
        InterviewSession configured =
                createSession(InterviewStatus.CONFIGURED, null);
        InterviewSession started =
                createSession(InterviewStatus.STARTED, 2);
        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID, CANDIDATE_ID
                )).thenReturn(Optional.of(configured))
                .thenReturn(Optional.of(started));
        when(questionGenerationClientProvider.getIfAvailable())
                .thenReturn(questionGenerationClient);
        when(candidateAccess.requireCandidate())
                .thenReturn(candidate(CANDIDATE_ID, CV_ID));
        when(parsedCvLookup.existsParsedCv(CV_ID)).thenReturn(true);
        when(interviewSessionRepository.markStarting(
                eq(INTERVIEW_SESSION_ID), eq(CANDIDATE_ID), any(Instant.class)
        )).thenReturn(1);
        when(questionGenerationClient.generateRoleBased(any()))
                .thenReturn(questionGenerationResponse());
        when(interviewSessionRepository.markStarted(
                eq(INTERVIEW_SESSION_ID), eq(CANDIDATE_ID), eq(2),
                any(Instant.class)
        )).thenReturn(1);

        InterviewStartResponseDto response = interviewStartService.startSession(
                CANDIDATE_ID, INTERVIEW_SESSION_ID
        );

        assertEquals(InterviewStatus.STARTED, response.session().status());
        assertEquals(2, response.session().totalQuestions());
        verify(parsedCvLookup).existsParsedCv(CV_ID);
        verify(questionGenerationClient).generateRoleBased(any());
        verify(interviewQuestionsRepository)
                .insert(any(InterviewQuestionsDocument.class));
    }

    @Test
    void shouldRejectJdBasedSessionWhenJdIsNotOwnedByCandidate() {

        InterviewSession session = createSession(
                InterviewType.JD_BASED,
                InterviewStatus.CONFIGURED,
                null
        );

        stubSession(session);

        when(parsedJdRepository.existsByJdIdAndCandidateId(
                JD_ID,
                CANDIDATE_ID
        )).thenReturn(false);

        assertStartFailure(
                InterviewSessionException.Code.JD_NOT_FOUND
        );

        verify(parsedJdRepository)
                .existsByJdIdAndCandidateId(
                        JD_ID,
                        CANDIDATE_ID
                );

        verifyNoSessionStart();

        verifyNoInteractions(
                interviewQuestionsRepository,
                questionGenerationClientProvider
        );
    }

    // ---------------------------------------------------------
    // Starting session recovery
    // ---------------------------------------------------------

    @Test
    void shouldRejectDuplicateStartWhileQuestionsAreUnavailable() {

        InterviewSession session =
                createSession(InterviewStatus.STARTING, null);

        stubSession(session);

        when(interviewQuestionsRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.empty());

        assertStartFailure(
                InterviewSessionException.Code
                        .SESSION_START_IN_PROGRESS
        );

        verify(interviewSessionRepository, never())
                .markStarted(
                        any(String.class),
                        any(String.class),
                        anyInt(),
                        any(Instant.class)
                );

        verifyNoInteractions(questionGenerationClientProvider);
    }

    @Test
    void shouldRecoverStartingSessionWithPersistedQuestions() {

        InterviewSession startingSession =
                createSession(InterviewStatus.STARTING, null);

        InterviewSession startedSession =
                createSession(InterviewStatus.STARTED, 2);

        InterviewQuestionsDocument questionsDocument =
                createQuestionsDocument(startingSession);

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                ))
                .thenReturn(Optional.of(startingSession))
                .thenReturn(Optional.of(startedSession));

        stubQuestions(questionsDocument);

        when(interviewSessionRepository.markStarted(
                eq(INTERVIEW_SESSION_ID),
                eq(CANDIDATE_ID),
                eq(2),
                any(Instant.class)
        )).thenReturn(1);

        InterviewStartResponseDto response =
                interviewStartService.startSession(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID
                );

        assertStartedResponse(
                response,
                questionsDocument
        );

        verify(interviewSessionRepository)
                .markStarted(
                        eq(INTERVIEW_SESSION_ID),
                        eq(CANDIDATE_ID),
                        eq(2),
                        any(Instant.class)
                );

        verify(interviewQuestionsRepository, never())
                .insert(any(InterviewQuestionsDocument.class));

        verifyNoInteractions(questionGenerationClientProvider);
    }

    @Test
    void shouldHandleConcurrentSessionFinalization() {

        InterviewSession startingSession =
                createSession(InterviewStatus.STARTING, null);

        InterviewSession startedSession =
                createSession(InterviewStatus.STARTED, 2);

        InterviewQuestionsDocument questionsDocument =
                createQuestionsDocument(startingSession);

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                ))
                .thenReturn(Optional.of(startingSession))
                .thenReturn(Optional.of(startedSession));

        stubQuestions(questionsDocument);

        // Another request has already finalized the session.
        when(interviewSessionRepository.markStarted(
                eq(INTERVIEW_SESSION_ID),
                eq(CANDIDATE_ID),
                eq(2),
                any(Instant.class)
        )).thenReturn(0);

        InterviewStartResponseDto response =
                interviewStartService.startSession(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID
                );

        assertStartedResponse(
                response,
                questionsDocument
        );

        verify(interviewQuestionsRepository, never())
                .insert(any(InterviewQuestionsDocument.class));

        verifyNoInteractions(questionGenerationClientProvider);
    }

    // ---------------------------------------------------------
    // Already started session
    // ---------------------------------------------------------

    @Test
    void shouldReturnExistingQuestionsForAlreadyStartedSession() {

        InterviewSession session =
                createSession(InterviewStatus.STARTED, 2);

        InterviewQuestionsDocument questionsDocument =
                createQuestionsDocument(session);

        stubSession(session);

        stubQuestions(questionsDocument);

        InterviewStartResponseDto response =
                interviewStartService.startSession(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID
                );

        assertStartedResponse(
                response,
                questionsDocument
        );

        verifyNoMoreInteractions(interviewSessionRepository);

        verify(interviewQuestionsRepository, never())
                .insert(any(InterviewQuestionsDocument.class));

        verifyNoInteractions(
                questionGenerationClientProvider,
                parsedJdRepository
        );
    }

    // ---------------------------------------------------------
    // Invalid lifecycle statuses
    // ---------------------------------------------------------

    @ParameterizedTest
    @EnumSource(
            value = InterviewStatus.class,
            names = {
                    "START_FAILED",
                    "IN_PROGRESS",
                    "COMPLETED",
                    "TERMINATED"
            }
    )
    void shouldRejectStartForInvalidSessionStatus(
            InterviewStatus status
    ) {

        InterviewSession session =
                createSession(status, null);

        stubSession(session);

        assertStartFailure(
                InterviewSessionException.Code.INVALID_SESSION_STATUS
        );

        verifyNoMoreInteractions(interviewSessionRepository);

        verifyNoInteractions(
                interviewQuestionsRepository,
                parsedJdRepository,
                questionGenerationClientProvider
        );
    }

    // ---------------------------------------------------------
    // Question persistence validation
    // ---------------------------------------------------------

    @Test
    void shouldRejectStartedSessionWithoutPersistedQuestions() {

        InterviewSession session =
                createSession(InterviewStatus.STARTED, 2);

        stubSession(session);

        when(interviewQuestionsRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.empty());

        assertStartFailure(
                InterviewSessionException.Code.PERSISTENCE_FAILED
        );

        verifyNoInteractions(questionGenerationClientProvider);
    }

    @Test
    void shouldRejectQuestionCountMismatch() {

        InterviewSession session =
                createSession(InterviewStatus.STARTED, 5);

        InterviewQuestionsDocument questionsDocument =
                createQuestionsDocument(session);

        stubSession(session);

        // Only two questions are actually persisted.
        stubQuestions(questionsDocument);

        assertStartFailure(
                InterviewSessionException.Code.PERSISTENCE_FAILED
        );

        verifyNoInteractions(questionGenerationClientProvider);
    }

    @Test
    void shouldRejectInvalidQuestionsDocument() {

        InterviewSession session =
                createSession(InterviewStatus.STARTED, 2);

        InterviewQuestionsDocument questionsDocument =
                createQuestionsDocument(session);

        // Simulate inconsistent persisted ownership data.
        questionsDocument.setCandidateId(new ObjectId().toHexString());

        stubSession(session);

        stubQuestions(questionsDocument);

        assertStartFailure(
                InterviewSessionException.Code.PERSISTENCE_FAILED
        );

        verifyNoInteractions(questionGenerationClientProvider);
    }

    // ---------------------------------------------------------
    // Database failures
    // ---------------------------------------------------------

    @Test
    void shouldHandleSessionFinalizationDatabaseFailure() {

        InterviewSession session =
                createSession(InterviewStatus.STARTING, null);

        InterviewQuestionsDocument questionsDocument =
                createQuestionsDocument(session);

        stubSession(session);

        stubQuestions(questionsDocument);

        when(interviewSessionRepository.markStarted(
                eq(INTERVIEW_SESSION_ID),
                eq(CANDIDATE_ID),
                eq(2),
                any(Instant.class)
        )).thenThrow(
                new DataAccessResourceFailureException(
                        "Database unavailable"
                )
        );

        assertStartFailure(
                InterviewSessionException.Code.PERSISTENCE_FAILED
        );

        // Retain STARTING for recovery and do not regenerate AI questions.
        verify(interviewSessionRepository, never())
                .markStartFailed(
                        any(String.class),
                        any(String.class),
                        any(Instant.class)
                );

        verify(interviewQuestionsRepository, never())
                .insert(any(InterviewQuestionsDocument.class));

        verifyNoInteractions(questionGenerationClientProvider);
    }

    @Test
    void shouldHandleSessionRetrievalDatabaseFailure() {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenThrow(
                new DataAccessResourceFailureException(
                        "Database unavailable"
                )
        );

        assertStartFailure(
                InterviewSessionException.Code.PERSISTENCE_FAILED
        );

        verifyNoInteractions(
                interviewQuestionsRepository,
                questionGenerationClientProvider,
                parsedJdRepository
        );
    }

    // ---------------------------------------------------------
    // Common assertions
    // ---------------------------------------------------------

    private void assertStartFailure(
            InterviewSessionException.Code expectedCode
    ) {

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewStartService.startSession(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID
                )
        );

        assertEquals(
                expectedCode,
                exception.getCode()
        );
    }

    private CandidateResponse.Candidate candidate(String id, String cvId) {
        return new CandidateResponse.Candidate(id, cvId, null, null, null);
    }

    private void assertStartedResponse(
            InterviewStartResponseDto response,
            InterviewQuestionsDocument questionsDocument
    ) {

        assertNotNull(response);

        assertNotNull(response.session());

        assertEquals(
                INTERVIEW_SESSION_ID,
                response.session().interviewSessionId()
        );

        assertEquals(
                InterviewStatus.STARTED,
                response.session().status()
        );

        assertEquals(
                2,
                response.session().totalQuestions()
        );

        assertNotNull(response.session().startedAt());

        assertNotNull(response.firstQuestion());

        assertEquals(
                questionsDocument.getQuestions()
                        .getFirst()
                        .getQuestionId(),
                response.firstQuestion().questionId()
        );

        assertEquals(
                1,
                response.firstQuestion().sequenceNumber()
        );

        assertEquals(
                QuestionCategory.TECHNICAL_SKILL,
                response.firstQuestion().category()
        );

        assertEquals(
                "Explain React component lifecycle.",
                response.firstQuestion().question()
        );

        assertEquals(
                List.of("React"),
                response.firstQuestion().skills()
        );
    }

    private void verifyNoSessionStart() {

        verify(interviewSessionRepository, never())
                .markStarting(
                        any(String.class),
                        any(String.class),
                        any(Instant.class)
                );

        verify(interviewSessionRepository, never())
                .markStarted(
                        any(String.class),
                        any(String.class),
                        anyInt(),
                        any(Instant.class)
                );

        verify(interviewSessionRepository, never())
                .markStartFailed(
                        any(String.class),
                        any(String.class),
                        any(Instant.class)
                );
    }

    // ---------------------------------------------------------
    // Common test fixtures
    // ---------------------------------------------------------

    private void stubSession(InterviewSession session) {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.of(session));
    }

    private void stubQuestions(
            InterviewQuestionsDocument questionsDocument
    ) {

        when(interviewQuestionsRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.of(questionsDocument));
    }

    private InterviewSession createSession(
            InterviewStatus status,
            Integer totalQuestions
    ) {

        return createSession(
                InterviewType.ROLE_BASED,
                status,
                totalQuestions
        );
    }

    private InterviewSession createSession(
            InterviewType interviewType,
            InterviewStatus status,
            Integer totalQuestions
    ) {

        boolean roleBased =
                interviewType == InterviewType.ROLE_BASED;

        return new InterviewSession(
                INTERVIEW_SESSION_ID,
                CANDIDATE_ID,
                CV_ID,
                roleBased ? null : JD_ID,
                interviewType,
                roleBased ? "UI Engineer" : null,
                roleBased ? 3 : null,
                roleBased ? 5 : null,
                List.of(
                        "React",
                        "TypeScript"
                ),
                status,
                totalQuestions,
                CREATED_AT,
                CREATED_AT,
                status == InterviewStatus.STARTED
                        ? STARTED_AT
                        : null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                InterviewEvaluationStatus.NOT_STARTED,
                null
        );
    }

    private InterviewQuestionsDocument createQuestionsDocument(
            InterviewSession session
    ) {

        return interviewQuestionsMapper.toDocument(
                session,
                questionGenerationResponse(),
                CREATED_AT
        );
    }

    private QuestionGenerationResponse questionGenerationResponse() {

        QuestionGenerationResponse.Question technicalQuestion =
                new QuestionGenerationResponse.Question(

                        "Explain React component lifecycle.",

                        List.of("React"),

                        List.of(
                                "Explains mounting",
                                "Explains updating",
                                "Explains unmounting"
                        )
                );

        QuestionGenerationResponse.Question softSkillQuestion =
                new QuestionGenerationResponse.Question(

                        "Describe your experience working in a team.",

                        List.of("Collaboration"),

                        List.of(
                                "Explains team context",
                                "Demonstrates collaboration"
                        )
                );

        return new QuestionGenerationResponse(

                        List.of(technicalQuestion),

                        List.of(softSkillQuestion),

                        List.of(),

                        null
                );

    }
}
