package org.welhire.b2c.interview.internal.service;

import org.bson.types.ObjectId;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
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
import org.welhire.b2c.interview.RecordingType;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.mapper.InterviewSessionMapper;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.storage.AzureInterviewRecordingStorageService;
import org.welhire.b2c.interview.internal.web.dto.RecordingCompleteRequestDto;
import org.welhire.b2c.interview.internal.web.dto.RecordingUploadRequestDto;
import org.welhire.b2c.interview.internal.web.dto.RecordingUploadResponseDto;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewRecordingServiceTest {

    private static final String CANDIDATE_ID =
            new ObjectId().toHexString();

    private static final String INTERVIEW_SESSION_ID =
            new ObjectId().toHexString();

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final String AUDIO_URL =
            "https://example.invalid/recordings/audio?snapshot=test";

    private static final String VIDEO_URL =
            "https://example.invalid/recordings/video?snapshot=test";

    private static final String ETAG =
            "\"0x8DE123456789ABC\"";

    private static final long SIZE_BYTES = 1000000L;

    private static final long MAX_AUDIO_BYTES = 52428800L;

    private static final long MAX_VIDEO_BYTES = 524288000L;

    private static ValidatorFactory validatorFactory;

    @Mock
    private InterviewSessionRepository interviewSessionRepository;

    @Mock
    private AzureInterviewRecordingStorageService recordingStorageService;

    private final InterviewSessionMapper interviewSessionMapper =
            spy(Mappers.getMapper(InterviewSessionMapper.class));

    private InterviewRecordingService interviewRecordingService;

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

        interviewRecordingService =
                new InterviewRecordingService(
                        interviewSessionRepository,
                        recordingStorageService,
                        interviewSessionMapper,
                        validatorFactory.getValidator(),
                        Duration.ofMinutes(30),
                        Duration.ofMinutes(30),
                        MAX_AUDIO_BYTES,
                        MAX_VIDEO_BYTES
                );
    }

    @ParameterizedTest
    @EnumSource(RecordingType.class)
    void shouldGenerateUploadAuthorization(
            RecordingType recordingType
    ) {

        stubSession(
                InterviewStatus.STARTED,
                null,
                null
        );

        String contentType =
                recordingType == RecordingType.AUDIO
                        ? "audio/webm"
                        : "video/webm";

        when(recordingStorageService.createUploadTarget(
                eq(INTERVIEW_SESSION_ID),
                eq(recordingType),
                eq(contentType),
                any(Instant.class)
        )).thenAnswer(invocation ->
                new RecordingUploadResponseDto(
                        recordingType,
                        "https://example.invalid/upload?test-sas",
                        contentType,
                        invocation.getArgument(3)
                )
        );

        var response =
                interviewRecordingService.createUpload(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID,
                        recordingType,
                        new RecordingUploadRequestDto(contentType)
                );

        assertEquals(recordingType, response.recordingType());

        assertEquals(contentType, response.contentType());

        assertTrue(
                response.expiresAt().isAfter(Instant.now())
        );

        assertFalse(
                response.toString().contains("test-sas")
        );

        verify(interviewSessionRepository, never())
                .saveRecordingUrl(
                        any(),
                        any(),
                        any(),
                        anyString(),
                        any()
                );
    }

    @Test
    void shouldRejectUploadForUnstartedInterview() {

        stubSession(
                InterviewStatus.CONFIGURED,
                null,
                null
        );

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewRecordingService.createUpload(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID,
                        RecordingType.VIDEO,
                        new RecordingUploadRequestDto("video/webm")
                )
        );

        assertEquals(
                InterviewSessionException.Code.INVALID_SESSION_STATUS,
                exception.getCode()
        );

        verifyNoInteractions(recordingStorageService);
    }

    @Test
    void shouldRejectUnsupportedContentType() {

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewRecordingService.createUpload(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID,
                        RecordingType.AUDIO,
                        new RecordingUploadRequestDto("video/webm")
                )
        );

        assertEquals(
                InterviewSessionException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(
                interviewSessionRepository,
                recordingStorageService
        );
    }

    @Test
    void shouldRejectUploadForFinalizedRecording() {

        stubSession(
                InterviewStatus.COMPLETED,
                null,
                VIDEO_URL
        );

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewRecordingService.createUpload(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID,
                        RecordingType.VIDEO,
                        new RecordingUploadRequestDto("video/webm")
                )
        );

        assertEquals(
                InterviewSessionException.Code.RECORDING_UPLOAD_CONFLICT,
                exception.getCode()
        );

        verifyNoInteractions(recordingStorageService);
    }

    @Test
    void shouldRejectInterviewNotOwnedByCandidate() {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.empty());

        assertCompleteFailure(
                RecordingType.VIDEO,
                SIZE_BYTES,
                ETAG,
                InterviewSessionException.Code
                        .INTERVIEW_SESSION_NOT_FOUND
        );

        verifyNoInteractions(recordingStorageService);
    }

    @ParameterizedTest
    @EnumSource(RecordingType.class)
    void shouldPersistRecordingUrl(
            RecordingType recordingType
    ) {

        String expectedUrl =
                recordingType == RecordingType.AUDIO
                        ? AUDIO_URL
                        : VIDEO_URL;

        InterviewSession original =
                createSession(
                        InterviewStatus.COMPLETED,
                        null,
                        null
                );

        InterviewSession updated =
                createSession(
                        InterviewStatus.COMPLETED,
                        recordingType == RecordingType.AUDIO
                                ? AUDIO_URL : null,
                        recordingType == RecordingType.VIDEO
                                ? VIDEO_URL : null
                );

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                ))
                .thenReturn(Optional.of(original))
                .thenReturn(Optional.of(updated));

        when(recordingStorageService.verifyUploadedRecording(
                INTERVIEW_SESSION_ID,
                recordingType,
                SIZE_BYTES,
                ETAG
        )).thenReturn(expectedUrl);

        when(interviewSessionRepository.saveRecordingUrl(
                eq(INTERVIEW_SESSION_ID),
                eq(CANDIDATE_ID),
                eq(recordingType),
                eq(expectedUrl),
                any(Instant.class)
        )).thenReturn(1);

        var response =
                interviewRecordingService.completeUpload(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID,
                        recordingType,
                        new RecordingCompleteRequestDto(
                                SIZE_BYTES,
                                ETAG
                        )
                );

        assertEquals(INTERVIEW_SESSION_ID, response.interviewSessionId());
        assertEquals(InterviewEvaluationStatus.NOT_STARTED,
                response.interviewEvaluationStatus());

        verify(interviewSessionMapper).toResponseDto(same(updated));

        assertEquals(
                InterviewStatus.COMPLETED,
                response.status()
        );

        verify(interviewSessionRepository)
                .saveRecordingUrl(
                        eq(INTERVIEW_SESSION_ID),
                        eq(CANDIDATE_ID),
                        eq(recordingType),
                        eq(expectedUrl),
                        any(Instant.class)
                );
    }

    @Test
    void shouldPreserveAudioWhenFinalizingVideo() {

        InterviewSession original =
                createSession(
                        InterviewStatus.COMPLETED,
                        AUDIO_URL,
                        null
                );

        InterviewSession updated =
                createSession(
                        InterviewStatus.COMPLETED,
                        AUDIO_URL,
                        VIDEO_URL
                );

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                ))
                .thenReturn(Optional.of(original))
                .thenReturn(Optional.of(updated));

        when(recordingStorageService.verifyUploadedRecording(
                INTERVIEW_SESSION_ID,
                RecordingType.VIDEO,
                SIZE_BYTES,
                ETAG
        )).thenReturn(VIDEO_URL);

        when(interviewSessionRepository.saveRecordingUrl(
                eq(INTERVIEW_SESSION_ID),
                eq(CANDIDATE_ID),
                eq(RecordingType.VIDEO),
                eq(VIDEO_URL),
                any(Instant.class)
        )).thenReturn(1);

        var response =
                interviewRecordingService.completeUpload(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID,
                        RecordingType.VIDEO,
                        new RecordingCompleteRequestDto(
                                SIZE_BYTES,
                                ETAG
                        )
                );

        assertEquals(INTERVIEW_SESSION_ID, response.interviewSessionId());
        assertEquals(InterviewStatus.COMPLETED, response.status());

        verify(interviewSessionMapper).toResponseDto(same(updated));

        verify(interviewSessionRepository)
                .saveRecordingUrl(
                        eq(INTERVIEW_SESSION_ID),
                        eq(CANDIDATE_ID),
                        eq(RecordingType.VIDEO),
                        eq(VIDEO_URL),
                        any(Instant.class)
                );

        verify(interviewSessionRepository, never())
                .saveRecordingUrl(
                        any(), any(), eq(RecordingType.AUDIO),
                        anyString(), any()
                );
    }

    @Test
    void shouldReturnAlreadyFinalizedRecording() {

        InterviewSession existingSession = createSession(
                InterviewStatus.COMPLETED,
                AUDIO_URL,
                VIDEO_URL
        );

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(Optional.of(existingSession));

        var response =
                interviewRecordingService.completeUpload(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID,
                        RecordingType.VIDEO,
                        new RecordingCompleteRequestDto(
                                SIZE_BYTES,
                                ETAG
                        )
                );

        assertEquals(INTERVIEW_SESSION_ID, response.interviewSessionId());
        assertEquals(InterviewStatus.COMPLETED, response.status());

        verify(interviewSessionMapper).toResponseDto(same(existingSession));

        verifyNoInteractions(recordingStorageService);

        verify(interviewSessionRepository, never())
                .saveRecordingUrl(
                        any(),
                        any(),
                        any(),
                        anyString(),
                        any()
                );
    }

    @Test
    void shouldRejectFinalizationWhileInterviewIsInProgress() {

        stubSession(
                InterviewStatus.IN_PROGRESS,
                null,
                null
        );

        assertCompleteFailure(
                RecordingType.VIDEO,
                SIZE_BYTES,
                ETAG,
                InterviewSessionException.Code.INVALID_SESSION_STATUS
        );

        verifyNoInteractions(recordingStorageService);
    }

    @ParameterizedTest
    @EnumSource(RecordingType.class)
    void shouldRejectOversizedRecording(
            RecordingType recordingType
    ) {

        long maximum =
                recordingType == RecordingType.AUDIO
                        ? MAX_AUDIO_BYTES
                        : MAX_VIDEO_BYTES;

        assertCompleteFailure(
                recordingType,
                maximum + 1,
                ETAG,
                InterviewSessionException.Code.INVALID_REQUEST
        );

        verifyNoInteractions(
                interviewSessionRepository,
                recordingStorageService
        );
    }

    @Test
    void shouldRejectWildcardEtag() {

        assertCompleteFailure(
                RecordingType.VIDEO,
                SIZE_BYTES,
                "*",
                InterviewSessionException.Code.INVALID_REQUEST
        );

        verifyNoInteractions(
                interviewSessionRepository,
                recordingStorageService
        );
    }

    @Test
    void shouldPropagateStorageFailure() {

        stubSession(
                InterviewStatus.COMPLETED,
                null,
                null
        );

        when(recordingStorageService.verifyUploadedRecording(
                INTERVIEW_SESSION_ID,
                RecordingType.VIDEO,
                SIZE_BYTES,
                ETAG
        )).thenThrow(
                new InterviewSessionException(
                        InterviewSessionException.Code
                                .RECORDING_STORAGE_FAILED,
                        "Storage unavailable"
                )
        );

        assertCompleteFailure(
                RecordingType.VIDEO,
                SIZE_BYTES,
                ETAG,
                InterviewSessionException.Code
                        .RECORDING_STORAGE_FAILED
        );

        verify(interviewSessionRepository, never())
                .saveRecordingUrl(
                        any(),
                        any(),
                        any(),
                        anyString(),
                        any()
                );
    }

    @Test
    void shouldHandleDatabaseFailure() {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenThrow(
                new DataAccessResourceFailureException(
                        "Database unavailable"
                )
        );

        assertCompleteFailure(
                RecordingType.VIDEO,
                SIZE_BYTES,
                ETAG,
                InterviewSessionException.Code.PERSISTENCE_FAILED
        );

        verifyNoInteractions(recordingStorageService);
    }

    @Test
    void shouldRejectMissingCandidateIdentity() {

        assertThrows(
                AccessDeniedException.class,
                () -> interviewRecordingService.createUpload(
                        null,
                        INTERVIEW_SESSION_ID,
                        RecordingType.VIDEO,
                        new RecordingUploadRequestDto("video/webm")
                )
        );

        verifyNoInteractions(
                interviewSessionRepository,
                recordingStorageService
        );
    }

    @Test
    void shouldReturnWinningRecordingAfterConcurrentFinalization() {

        InterviewSession original =
                createSession(
                        InterviewStatus.COMPLETED,
                        null,
                        null
                );

        InterviewSession winningSession =
                createSession(
                        InterviewStatus.COMPLETED,
                        null,
                        VIDEO_URL
                );

        String competingUrl =
                "https://example.invalid/recordings/video?snapshot=other";

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                ))
                .thenReturn(Optional.of(original))
                .thenReturn(Optional.of(winningSession));

        when(recordingStorageService.verifyUploadedRecording(
                INTERVIEW_SESSION_ID,
                RecordingType.VIDEO,
                SIZE_BYTES,
                ETAG
        )).thenReturn(competingUrl);

        when(interviewSessionRepository.saveRecordingUrl(
                eq(INTERVIEW_SESSION_ID),
                eq(CANDIDATE_ID),
                eq(RecordingType.VIDEO),
                eq(competingUrl),
                any(Instant.class)
        )).thenReturn(0);

        var response =
                interviewRecordingService.completeUpload(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID,
                        RecordingType.VIDEO,
                        new RecordingCompleteRequestDto(
                                SIZE_BYTES,
                                ETAG
                        )
                );

        assertEquals(INTERVIEW_SESSION_ID, response.interviewSessionId());
        assertEquals(InterviewStatus.COMPLETED, response.status());

        verify(interviewSessionMapper).toResponseDto(same(winningSession));

        verify(interviewSessionRepository)
                .saveRecordingUrl(
                        eq(INTERVIEW_SESSION_ID),
                        eq(CANDIDATE_ID),
                        eq(RecordingType.VIDEO),
                        eq(competingUrl),
                        any(Instant.class)
                );

        verify(interviewSessionRepository, times(1))
                .saveRecordingUrl(any(), any(), any(), anyString(), any());
    }

    private void assertCompleteFailure(
            RecordingType recordingType,
            long sizeBytes,
            String etag,
            InterviewSessionException.Code expectedCode
    ) {

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> interviewRecordingService.completeUpload(
                        CANDIDATE_ID,
                        INTERVIEW_SESSION_ID,
                        recordingType,
                        new RecordingCompleteRequestDto(
                                sizeBytes,
                                etag
                        )
                )
        );

        assertEquals(expectedCode, exception.getCode());
    }

    private void stubSession(
            InterviewStatus status,
            String audioUrl,
            String videoUrl
    ) {

        when(interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
                        INTERVIEW_SESSION_ID,
                        CANDIDATE_ID
                )).thenReturn(
                Optional.of(
                        createSession(
                                status,
                                audioUrl,
                                videoUrl
                        )
                )
        );
    }

    private InterviewSession createSession(
            InterviewStatus status,
            String audioUrl,
            String videoUrl
    ) {

        Instant now = Instant.now();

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

                now.minusSeconds(900),

                now,

                started ? now.minusSeconds(800) : null,

                status == InterviewStatus.COMPLETED
                        ? now : null,

                status == InterviewStatus.TERMINATED
                        ? now : null,

                audioUrl,

                videoUrl,

                audioUrl != null ? now : null,

                videoUrl != null ? now : null,

                null,

                InterviewEvaluationStatus.NOT_STARTED,

                null
        );
    }
}
