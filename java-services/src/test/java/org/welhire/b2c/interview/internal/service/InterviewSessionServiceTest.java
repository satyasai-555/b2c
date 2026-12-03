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
import org.mockito.ArgumentCaptor;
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
import org.welhire.b2c.interview.internal.repository.ParsedJdRepository;
import org.welhire.b2c.interview.internal.web.dto.InterviewSessionRequestDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewSessionResponseDto;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewSessionServiceTest {

    private static final String CANDIDATE_ID = new ObjectId().toHexString();

    private static final String OTHER_CANDIDATE_ID = new ObjectId().toHexString();

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final String JD_ID = new ObjectId().toHexString();

    private static final String INTERVIEW_SESSION_ID = new ObjectId().toHexString();

    private static ValidatorFactory validatorFactory;

    @Mock
    private InterviewSessionRepository interviewSessionRepository;

    @Mock
    private ParsedJdRepository parsedJdRepository;

    private final InterviewSessionMapper interviewSessionMapper =
            Mappers.getMapper(InterviewSessionMapper.class);

    private InterviewSessionService interviewSessionService;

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

        interviewSessionService =
                new InterviewSessionService(
                        interviewSessionRepository,
                        parsedJdRepository,
                        interviewSessionMapper,
                        validatorFactory.getValidator()
                );
    }

    // ---------------------------------------------------------
    // Successful session creation
    // ---------------------------------------------------------

    @Test
    void shouldCreateRoleBasedInterviewSession() {

        InterviewSessionRequestDto request =
                createRoleBasedRequest();

        when(interviewSessionRepository.insertConfigured(
                any(InterviewSession.class)
        )).thenReturn(1);

        InterviewSessionResponseDto response =
                interviewSessionService.createSession(
                        CANDIDATE_ID,
                        CV_ID,
                        request
                );

        assertNotNull(response);
        assertNotNull(response.interviewSessionId());

        assertEquals(CV_ID, response.cvId());

        assertEquals(
                InterviewType.ROLE_BASED,
                response.interviewType()
        );

        assertEquals(
                InterviewStatus.CONFIGURED,
                response.status()
        );

        assertEquals("UI Engineer", response.targetRole());
        assertEquals(3, response.minExperience());
        assertEquals(5, response.maxExperience());

        assertEquals(
                request.selectedSkills(),
                response.selectedSkills()
        );

        assertNull(response.jdId());
        assertNull(response.totalQuestions());
        assertNull(response.startedAt());
        assertNull(response.completedAt());
        assertNull(response.terminatedAt());

        assertNotNull(response.createdAt());
        assertNotNull(response.updatedAt());

        ArgumentCaptor<InterviewSession> sessionCaptor =
                ArgumentCaptor.forClass(InterviewSession.class);

        verify(interviewSessionRepository)
                .insertConfigured(sessionCaptor.capture());

        InterviewSession persistedSession =
                sessionCaptor.getValue();

        assertEquals(CV_ID, persistedSession.cvId());

        assertEquals(
                CANDIDATE_ID,
                persistedSession.candidateId()
        );

        assertEquals(
                response.interviewSessionId(),
                persistedSession.interviewSessionId()
        );

        assertEquals(
                response.createdAt(),
                persistedSession.createdAt()
        );

        verifyNoInteractions(parsedJdRepository);
    }

    @Test
    void shouldCreateJdBasedInterviewSession() {

        InterviewSessionRequestDto request =
                createJdBasedRequest();

        when(parsedJdRepository.existsByJdIdAndCandidateId(
                JD_ID,
                CANDIDATE_ID
        )).thenReturn(true);

        when(interviewSessionRepository.insertConfigured(
                any(InterviewSession.class)
        )).thenReturn(1);

        InterviewSessionResponseDto response =
                interviewSessionService.createSession(
                        CANDIDATE_ID,
                        CV_ID,
                        request
                );

        assertNotNull(response);
        assertNotNull(response.interviewSessionId());

        assertEquals(CV_ID, response.cvId());
        assertEquals(JD_ID, response.jdId());

        assertEquals(
                InterviewType.JD_BASED,
                response.interviewType()
        );

        assertEquals(
                InterviewStatus.CONFIGURED,
                response.status()
        );

        assertEquals(
                request.selectedSkills(),
                response.selectedSkills()
        );

        assertNull(response.targetRole());
        assertNull(response.minExperience());
        assertNull(response.maxExperience());
        assertNull(response.totalQuestions());
        assertNull(response.startedAt());

        verify(parsedJdRepository)
                .existsByJdIdAndCandidateId(
                        JD_ID,
                        CANDIDATE_ID
                );

        ArgumentCaptor<InterviewSession> sessionCaptor =
                ArgumentCaptor.forClass(InterviewSession.class);

        verify(interviewSessionRepository)
                .insertConfigured(sessionCaptor.capture());

        InterviewSession persistedSession =
                sessionCaptor.getValue();

        assertEquals(CV_ID, persistedSession.cvId());

        assertEquals(
                CANDIDATE_ID,
                persistedSession.candidateId()
        );

        assertEquals(JD_ID, persistedSession.jdId());

        assertEquals(
                response.interviewSessionId(),
                persistedSession.interviewSessionId()
        );
    }

    @Test
    void shouldNormalizeSelectedSkills() {

        InterviewSessionRequestDto request =
                new InterviewSessionRequestDto(
                        InterviewType.ROLE_BASED,
                        null,
                        " UI Engineer ",
                        3,
                        5,
                        List.of(
                                " React ",
                                "TypeScript",
                                "Web   performance"
                        )
                );

        when(interviewSessionRepository.insertConfigured(
                any(InterviewSession.class)
        )).thenReturn(1);

        InterviewSessionResponseDto response =
                interviewSessionService.createSession(
                        CANDIDATE_ID,
                        CV_ID,
                        request
                );

        assertEquals(
                List.of(
                        "React",
                        "TypeScript",
                        "Web performance"
                ),
                response.selectedSkills()
        );

        assertEquals(
                "UI Engineer",
                response.targetRole()
        );

        ArgumentCaptor<InterviewSession> sessionCaptor =
                ArgumentCaptor.forClass(InterviewSession.class);

        verify(interviewSessionRepository)
                .insertConfigured(sessionCaptor.capture());

        assertEquals(
                response.selectedSkills(),
                sessionCaptor.getValue().selectedSkills()
        );
    }

    // ---------------------------------------------------------
    // Candidate and request validation
    // ---------------------------------------------------------

    @Test
    void shouldRejectMissingCandidateId() {

        assertThrows(
                AccessDeniedException.class,
                () -> interviewSessionService.createSession(
                        null,
                        CV_ID,
                        createRoleBasedRequest()
                )
        );

        verifyNoInteractions(
                interviewSessionRepository,
                parsedJdRepository
        );
    }

    @Test
    void shouldRejectNullRequest() {

        assertInvalidRequest(null);
    }

    @Test
    void shouldRejectMissingCvId() {
        assertInvalidCurrentCvId(null);
    }

    @Test
    void shouldRejectMalformedCvId() {
        assertInvalidCurrentCvId("invalid-cv-id");
    }

    private void assertInvalidCurrentCvId(String cvId) {
        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewSessionService.createSession(
                        CANDIDATE_ID,
                        cvId,
                        createRoleBasedRequest()
                )
        );

        assertEquals(
                InterviewSessionException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(interviewSessionRepository, parsedJdRepository);
    }

    @Test
    void shouldRejectMissingInterviewType() {

        InterviewSessionRequestDto request =
                new InterviewSessionRequestDto(
                        null,
                        null,
                        "UI Engineer",
                        3,
                        5,
                        List.of("React")
                );

        assertInvalidRequest(request);
    }

    // ---------------------------------------------------------
    // Role-based context validation
    // ---------------------------------------------------------

    @Test
    void shouldRejectMissingTargetRole() {

        InterviewSessionRequestDto request =
                new InterviewSessionRequestDto(
                        InterviewType.ROLE_BASED,
                        null,
                        null,
                        3,
                        5,
                        List.of("React")
                );

        assertInvalidRequest(request);
    }

    @Test
    void shouldRejectMissingMinimumExperience() {

        InterviewSessionRequestDto request =
                new InterviewSessionRequestDto(
                        InterviewType.ROLE_BASED,
                        null,
                        "UI Engineer",
                        null,
                        5,
                        List.of("React")
                );

        assertInvalidRequest(request);
    }

    @Test
    void shouldRejectInvalidExperienceRange() {

        InterviewSessionRequestDto request =
                new InterviewSessionRequestDto(
                        InterviewType.ROLE_BASED,
                        null,
                        "UI Engineer",
                        5,
                        3,
                        List.of("React")
                );

        assertInvalidRequest(request);
    }

    @Test
    void shouldRejectJdIdForRoleBasedInterview() {

        InterviewSessionRequestDto request =
                new InterviewSessionRequestDto(
                        InterviewType.ROLE_BASED,
                        JD_ID,
                        "UI Engineer",
                        3,
                        5,
                        List.of("React")
                );

        assertInvalidRequest(request);
    }

    // ---------------------------------------------------------
    // JD-based context validation
    // ---------------------------------------------------------

    @Test
    void shouldRejectMissingJdId() {

        InterviewSessionRequestDto request =
                new InterviewSessionRequestDto(
                        InterviewType.JD_BASED,
                        null,
                        null,
                        null,
                        null,
                        List.of("React")
                );

        assertInvalidRequest(request);
    }

    @Test
    void shouldRejectRoleContextForJdBasedInterview() {

        InterviewSessionRequestDto request =
                new InterviewSessionRequestDto(
                        InterviewType.JD_BASED,
                        JD_ID,
                        "UI Engineer",
                        3,
                        5,
                        List.of("React")
                );

        assertInvalidRequest(request);
    }

    // ---------------------------------------------------------
    // Selected skills validation
    // ---------------------------------------------------------

    @Test
    void shouldRejectEmptySelectedSkills() {

        InterviewSessionRequestDto request =
                createRoleBasedRequestWithSkills(List.of());

        assertInvalidRequest(request);
    }

    @Test
    void shouldRejectDuplicateSelectedSkills() {

        InterviewSessionRequestDto request =
                createRoleBasedRequestWithSkills(
                        List.of(
                                "React",
                                " react "
                        )
                );

        assertInvalidRequest(request);
    }

    @Test
    void shouldRejectMoreThanFifteenSelectedSkills() {

        List<String> skills =
                IntStream.rangeClosed(1, 16)
                        .mapToObj(number -> "Skill " + number)
                        .toList();

        InterviewSessionRequestDto request =
                createRoleBasedRequestWithSkills(skills);

        assertInvalidRequest(request);
    }

    @Test
    void shouldRejectBlankSelectedSkill() {

        InterviewSessionRequestDto request =
                createRoleBasedRequestWithSkills(
                        List.of(
                                "React",
                                "   "
                        )
                );

        assertInvalidRequest(request);
    }

    @Test
    void shouldRejectSkillExceedingMaximumLength() {

        InterviewSessionRequestDto request =
                createRoleBasedRequestWithSkills(
                        List.of("A".repeat(61))
                );

        assertInvalidRequest(request);
    }

    // ---------------------------------------------------------
    // JD ownership validation
    // ---------------------------------------------------------

    @Test
    void shouldRejectJdNotOwnedByCandidate() {

        InterviewSessionRequestDto request =
                createJdBasedRequest();

        when(parsedJdRepository.existsByJdIdAndCandidateId(
                JD_ID,
                CANDIDATE_ID
        )).thenReturn(false);

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewSessionService.createSession(
                        CANDIDATE_ID,
                        CV_ID,
                        request
                )
        );

        assertEquals(
                InterviewSessionException.Code.JD_NOT_FOUND,
                exception.getCode()
        );

        verify(parsedJdRepository)
                .existsByJdIdAndCandidateId(
                        JD_ID,
                        CANDIDATE_ID
                );

        verifyNoInteractions(interviewSessionRepository);
    }

    // ---------------------------------------------------------
    // PostgreSQL persistence failures
    // ---------------------------------------------------------

    @Test
    void shouldHandleSessionPersistenceFailure() {

        when(interviewSessionRepository.insertConfigured(
                any(InterviewSession.class)
        )).thenThrow(
                new DataAccessResourceFailureException(
                        "Database unavailable"
                )
        );

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewSessionService.createSession(
                        CANDIDATE_ID,
                        CV_ID,
                        createRoleBasedRequest()
                )
        );

        assertEquals(
                InterviewSessionException.Code.PERSISTENCE_FAILED,
                exception.getCode()
        );

        verify(interviewSessionRepository, times(1))
                .insertConfigured(any(InterviewSession.class));

        verifyNoInteractions(parsedJdRepository);
    }

    @Test
    void shouldHandleZeroRowsInserted() {

        when(interviewSessionRepository.insertConfigured(
                any(InterviewSession.class)
        )).thenReturn(0);

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewSessionService.createSession(
                        CANDIDATE_ID,
                        CV_ID,
                        createRoleBasedRequest()
                )
        );

        assertEquals(
                InterviewSessionException.Code.PERSISTENCE_FAILED,
                exception.getCode()
        );

        verify(interviewSessionRepository, times(1))
                .insertConfigured(any(InterviewSession.class));
    }

    // ---------------------------------------------------------
    // Interview session retrieval
    // ---------------------------------------------------------

    @Test
    void shouldRetrieveCandidateOwnedSession() {

        InterviewSession session =
                createPersistedSession();

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.of(session));

        InterviewSessionResponseDto response =
                interviewSessionService.getSession(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID
                );

        assertNotNull(response);

        assertEquals(
                INTERVIEW_SESSION_ID,
                response.interviewSessionId()
        );

        assertEquals(CV_ID, response.cvId());

        assertEquals(
                InterviewType.ROLE_BASED,
                response.interviewType()
        );

        assertEquals(
                InterviewStatus.CONFIGURED,
                response.status()
        );

        assertEquals(
                session.selectedSkills(),
                response.selectedSkills()
        );

        assertEquals(
                session.createdAt(),
                response.createdAt()
        );

        verify(interviewSessionRepository)
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                );

        verifyNoInteractions(parsedJdRepository);
    }

    @Test
    void shouldRejectSessionNotOwnedByCandidate() {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        OTHER_CANDIDATE_ID
                )).thenReturn(Optional.empty());

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewSessionService.getSession(
                        OTHER_CANDIDATE_ID,
                        INTERVIEW_SESSION_ID
                )
        );

        assertEquals(
                InterviewSessionException.Code
                        .INTERVIEW_SESSION_NOT_FOUND,
                exception.getCode()
        );

        verify(interviewSessionRepository)
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        OTHER_CANDIDATE_ID
                );
    }

    @Test
    void shouldRejectMissingInterviewSessionId() {

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewSessionService.getSession(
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
                parsedJdRepository
        );
    }

    @Test
    void shouldRejectSessionRetrievalWithoutCandidateId() {

        assertThrows(
                AccessDeniedException.class,
                () -> interviewSessionService.getSession(
                        null,
                        INTERVIEW_SESSION_ID
                )
        );

        verifyNoInteractions(
                interviewSessionRepository,
                parsedJdRepository
        );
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

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewSessionService.getSession(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID
                )
        );

        assertEquals(
                InterviewSessionException.Code.PERSISTENCE_FAILED,
                exception.getCode()
        );

        verify(interviewSessionRepository, times(1))
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                );
    }

    // ---------------------------------------------------------
    // Common assertions and test fixtures
    // ---------------------------------------------------------

    private void assertInvalidRequest(
            InterviewSessionRequestDto request
    ) {

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewSessionService.createSession(
                        CANDIDATE_ID,
                        CV_ID,
                        request
                )
        );

        assertEquals(
                InterviewSessionException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(
                interviewSessionRepository,
                parsedJdRepository
        );
    }

    private InterviewSessionRequestDto createRoleBasedRequest() {

        return createRoleBasedRequestWithSkills(
                List.of(
                        "React",
                        "JavaScript",
                        "TypeScript",
                        "Testing",
                        "GraphQL"
                )
        );
    }

    private InterviewSessionRequestDto
    createRoleBasedRequestWithSkills(List<String> selectedSkills) {

        return new InterviewSessionRequestDto(
                InterviewType.ROLE_BASED,
                null,
                "UI Engineer",
                3,
                5,
                selectedSkills
        );
    }

    private InterviewSessionRequestDto createJdBasedRequest() {

        return new InterviewSessionRequestDto(
                InterviewType.JD_BASED,
                JD_ID,
                null,
                null,
                null,
                List.of(
                        "React",
                        "TypeScript",
                        "Next.js",
                        "Testing",
                        "GraphQL"
                )
        );
    }

    private InterviewSession createPersistedSession() {

        Instant now = Instant.parse(
                "2026-11-27T10:30:00Z"
        );

        return new InterviewSession(
                INTERVIEW_SESSION_ID,
                CANDIDATE_ID,
                CV_ID,
                null,
                InterviewType.ROLE_BASED,
                "UI Engineer",
                3,
                5,
                List.of(
                        "React",
                        "JavaScript",
                        "TypeScript",
                        "Testing",
                        "GraphQL"
                ),
                InterviewStatus.CONFIGURED,
                null,
                now,
                now,
                null,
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
}
