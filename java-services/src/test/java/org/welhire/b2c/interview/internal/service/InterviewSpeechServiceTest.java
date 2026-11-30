package org.welhire.b2c.interview.internal.service;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.speech.client.AzureSpeechTokenClient;
import org.welhire.b2c.interview.internal.web.dto.SpeechTokenResponseDto;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewSpeechServiceTest {

    private static final String CANDIDATE_ID =
            new ObjectId().toHexString();

    private static final String INTERVIEW_SESSION_ID =
            new ObjectId().toHexString();

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final Instant NOW =
            Instant.parse("2026-11-28T05:30:00Z");

    @Mock
    private InterviewSessionRepository interviewSessionRepository;

    @Mock
    private ObjectProvider<AzureSpeechTokenClient>
            azureSpeechTokenClientProvider;

    @Mock
    private AzureSpeechTokenClient azureSpeechTokenClient;

    private InterviewSpeechService interviewSpeechService;

    @BeforeEach
    void setUp() {

        interviewSpeechService =
                new InterviewSpeechService(
                        interviewSessionRepository,
                        azureSpeechTokenClientProvider
                );
    }

    // ---------------------------------------------------------
    // Successful token generation
    // ---------------------------------------------------------

    @ParameterizedTest
    @EnumSource(
            value = InterviewStatus.class,
            names = {
                    "STARTED",
                    "IN_PROGRESS"
            }
    )
    void shouldGenerateTokenForEligibleInterview(
            InterviewStatus status
    ) {

        stubSession(status);

        when(azureSpeechTokenClientProvider.getIfAvailable())
                .thenReturn(azureSpeechTokenClient);

        SpeechTokenResponseDto expectedResponse =
                createTokenResponse();

        when(azureSpeechTokenClient.issueToken())
                .thenReturn(expectedResponse);

        SpeechTokenResponseDto response =
                generateToken();

        assertNotNull(response);

        assertEquals(
                expectedResponse.token(),
                response.token()
        );

        assertEquals(
                expectedResponse.region(),
                response.region()
        );

        assertEquals(
                expectedResponse.expiresAt(),
                response.expiresAt()
        );

        assertEquals(
                expectedResponse.refreshAfter(),
                response.refreshAfter()
        );

        verify(azureSpeechTokenClient, times(1))
                .issueToken();

        verify(interviewSessionRepository, times(2))
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                );

        verifyNoMoreInteractions(interviewSessionRepository);
    }

    // ---------------------------------------------------------
    // Request and ownership validation
    // ---------------------------------------------------------

    @Test
    void shouldRejectMissingCandidateId() {

        assertThrows(
                AccessDeniedException.class,
                () -> interviewSpeechService.generateSpeechToken(
                        null,
                        INTERVIEW_SESSION_ID
                )
        );

        verifyNoInteractions(
                interviewSessionRepository,
                azureSpeechTokenClientProvider,
                azureSpeechTokenClient
        );
    }

    @Test
    void shouldRejectMissingInterviewSessionId() {

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewSpeechService.generateSpeechToken(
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
                azureSpeechTokenClientProvider,
                azureSpeechTokenClient
        );
    }

    @Test
    void shouldRejectInterviewNotOwnedByCandidate() {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.empty());

        assertTokenFailure(
                InterviewSessionException.Code
                        .INTERVIEW_SESSION_NOT_FOUND
        );

        verifyNoInteractions(
                azureSpeechTokenClientProvider,
                azureSpeechTokenClient
        );
    }

    // ---------------------------------------------------------
    // Interview lifecycle validation
    // ---------------------------------------------------------

    @ParameterizedTest
    @EnumSource(
            value = InterviewStatus.class,
            names = {
                    "CONFIGURED",
                    "STARTING",
                    "START_FAILED",
                    "COMPLETED",
                    "TERMINATED"
            }
    )
    void shouldRejectIneligibleInterviewStatus(
            InterviewStatus status
    ) {

        stubSession(status);

        assertTokenFailure(
                InterviewSessionException.Code
                        .INVALID_SESSION_STATUS
        );

        verifyNoInteractions(
                azureSpeechTokenClientProvider,
                azureSpeechTokenClient
        );
    }

    @Test
    void shouldRejectTokenIfInterviewTerminatesDuringRequest() {

        InterviewSession startedSession =
                createSession(InterviewStatus.IN_PROGRESS);

        InterviewSession terminatedSession =
                createSession(InterviewStatus.TERMINATED);

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                ))
                .thenReturn(Optional.of(startedSession))
                .thenReturn(Optional.of(terminatedSession));

        when(azureSpeechTokenClientProvider.getIfAvailable())
                .thenReturn(azureSpeechTokenClient);

        when(azureSpeechTokenClient.issueToken())
                .thenReturn(createTokenResponse());

        assertTokenFailure(
                InterviewSessionException.Code
                        .INVALID_SESSION_STATUS
        );

        verify(azureSpeechTokenClient, times(1))
                .issueToken();
    }

    // ---------------------------------------------------------
    // Integration availability and failures
    // ---------------------------------------------------------

    @Test
    void shouldRejectWhenAzureSpeechIntegrationIsDisabled() {

        stubSession(InterviewStatus.STARTED);

        when(azureSpeechTokenClientProvider.getIfAvailable())
                .thenReturn(null);

        assertTokenFailure(
                InterviewSessionException.Code.SERVICE_UNAVAILABLE
        );

        verifyNoInteractions(azureSpeechTokenClient);
    }

    @Test
    void shouldPropagateAzureSpeechTokenFailure() {

        stubSession(InterviewStatus.IN_PROGRESS);

        when(azureSpeechTokenClientProvider.getIfAvailable())
                .thenReturn(azureSpeechTokenClient);

        when(azureSpeechTokenClient.issueToken())
                .thenThrow(
                        new InterviewSessionException(
                                InterviewSessionException.Code
                                        .SPEECH_TOKEN_REQUEST_FAILED,
                                "Token request failed"
                        )
                );

        assertTokenFailure(
                InterviewSessionException.Code
                        .SPEECH_TOKEN_REQUEST_FAILED
        );

        verify(azureSpeechTokenClient, times(1))
                .issueToken();
    }

    @Test
    void shouldHandleInterviewSessionDatabaseFailure() {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenThrow(
                new DataAccessResourceFailureException(
                        "Database unavailable"
                )
        );

        assertTokenFailure(
                InterviewSessionException.Code.PERSISTENCE_FAILED
        );

        verifyNoInteractions(
                azureSpeechTokenClientProvider,
                azureSpeechTokenClient
        );
    }

    // ---------------------------------------------------------
    // Common test helpers
    // ---------------------------------------------------------

    private SpeechTokenResponseDto generateToken() {

        return interviewSpeechService.generateSpeechToken(
                CANDIDATE_ID,
                INTERVIEW_SESSION_ID
        );
    }

    private void assertTokenFailure(
            InterviewSessionException.Code expectedCode
    ) {

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                this::generateToken
        );

        assertEquals(
                expectedCode,
                exception.getCode()
        );
    }

    private void stubSession(InterviewStatus status) {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(
                Optional.of(createSession(status))
        );
    }

    private SpeechTokenResponseDto createTokenResponse() {

        return new SpeechTokenResponseDto(

                "test-authorization-token",

                "centralindia",

                NOW.plusSeconds(600),

                NOW.plusSeconds(480)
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
                started ? 5 : null,
                NOW,
                NOW,
                started ? NOW : null,
                status == InterviewStatus.COMPLETED
                        ? NOW
                        : null,
                status == InterviewStatus.TERMINATED
                        ? NOW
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