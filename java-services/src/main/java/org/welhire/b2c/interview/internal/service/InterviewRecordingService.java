package org.welhire.b2c.interview.internal.service;

import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.RecordingType;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.mapper.InterviewSessionMapper;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.storage.AzureInterviewRecordingStorageService;
import org.welhire.b2c.interview.internal.web.dto.InterviewSessionResponseDto;
import org.welhire.b2c.interview.internal.web.dto.RecordingCompleteRequestDto;
import org.welhire.b2c.interview.internal.web.dto.RecordingUploadRequestDto;
import org.welhire.b2c.interview.internal.web.dto.RecordingUploadResponseDto;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Slf4j
@Service
public class InterviewRecordingService {

    private final InterviewSessionRepository interviewSessionRepository;

    private final AzureInterviewRecordingStorageService recordingStorageService;

    private final InterviewSessionMapper interviewSessionMapper;

    private final Validator validator;

    private final Duration uploadUrlLifetime;

    private final Duration finalizationWindow;

    private final long maxAudioBytes;

    private final long maxVideoBytes;

    public InterviewRecordingService(
            InterviewSessionRepository interviewSessionRepository,
            AzureInterviewRecordingStorageService recordingStorageService,
            InterviewSessionMapper interviewSessionMapper,
            Validator validator,

            @Value("${app.storage.azure.recording-upload-url-lifetime}")
            Duration uploadUrlLifetime,

            @Value("${app.storage.azure.recording-finalization-window}")
            Duration finalizationWindow,

            @Value("${app.storage.azure.recording-max-audio-bytes}")
            long maxAudioBytes,

            @Value("${app.storage.azure.recording-max-video-bytes}")
            long maxVideoBytes
    ) {

        if (inValidDuration(uploadUrlLifetime)
                || inValidDuration(finalizationWindow)
                || maxAudioBytes <= 0
                || maxVideoBytes <= 0) {

            throw new IllegalArgumentException(
                    "Invalid interview recording configuration"
            );
        }

        this.interviewSessionRepository = interviewSessionRepository;

        this.recordingStorageService = recordingStorageService;

        this.interviewSessionMapper = interviewSessionMapper;

        this.validator = validator;

        this.uploadUrlLifetime = uploadUrlLifetime;

        this.finalizationWindow = finalizationWindow;

        this.maxAudioBytes = maxAudioBytes;

        this.maxVideoBytes = maxVideoBytes;
    }

    public RecordingUploadResponseDto createUpload(
            String candidateId,
            String interviewSessionId,
            RecordingType recordingType,
            RecordingUploadRequestDto request
    ) {

        return execute(
                "CREATE_UPLOAD",
                candidateId,
                interviewSessionId,
                recordingType,
                () -> {

                    validateRequest(request);

                    String contentType =
                            request.contentType()
                                    .strip()
                                    .toLowerCase(Locale.ROOT);

                    if (!recordingType.supportsContentType(
                            contentType
                    )) {

                        throw invalidRequest(
                                "Unsupported recording content type"
                        );
                    }

                    InterviewSession session =
                            requireSession(
                                    candidateId,
                                    interviewSessionId
                            );

                    validateUploadWindow(session);

                    if (hasRecording(session, recordingType)) {

                        throw new InterviewSessionException(
                                InterviewSessionException.Code
                                        .RECORDING_UPLOAD_CONFLICT,
                                "Recording is already finalized"
                        );
                    }

                    Instant expiresAt =
                            calculateUploadExpiry(session);

                    RecordingUploadResponseDto response =
                            recordingStorageService.createUploadTarget(
                                    interviewSessionId,
                                    recordingType,
                                    contentType,
                                    expiresAt
                            );

                    // Recheck eligibility after the external call.
                    InterviewSession currentSession =
                            requireSession(
                                    candidateId,
                                    interviewSessionId
                            );

                    validateUploadWindow(currentSession);

                    if (hasRecording(
                            currentSession,
                            recordingType
                    )) {

                        throw new InterviewSessionException(
                                InterviewSessionException.Code
                                        .RECORDING_UPLOAD_CONFLICT,
                                "Recording is already finalized"
                        );
                    }

                    return response;
                }
        );
    }

    public InterviewSessionResponseDto completeUpload(
            String candidateId,
            String interviewSessionId,
            RecordingType recordingType,
            RecordingCompleteRequestDto request
    ) {

        return execute(
                "COMPLETE_UPLOAD",
                candidateId,
                interviewSessionId,
                recordingType,
                () -> {

                    validateRequest(request);

                    validateRecordingSize(
                            recordingType,
                            request.sizeBytes()
                    );

                    validateEtag(request.etag());

                    InterviewSession session =
                            requireSession(
                                    candidateId,
                                    interviewSessionId
                            );

                    /*
                     * First successful finalization wins.
                     * Repeated completion requests return the
                     * already persisted recording reference.
                     */
                    if (hasRecording(session, recordingType)) {

                        log.info(
                                "Recording already finalized. " +
                                        "candidateId={}, interviewSessionId={}, " +
                                        "recordingType={}",
                                candidateId,
                                interviewSessionId,
                                recordingType
                        );

                        return interviewSessionMapper
                                .toResponseDto(session);
                    }

                    if (!isTerminal(session)) {

                        throw invalidStatus(
                                "Interview must end before recording finalization"
                        );
                    }

                    validateUploadWindow(session);

                    String blobUrl =
                            recordingStorageService
                                    .verifyUploadedRecording(
                                            interviewSessionId,
                                            recordingType,
                                            request.sizeBytes(),
                                            request.etag()
                                    );

                    log.info(
                            "Recording storage verification completed. " +
                                    "candidateId={}, interviewSessionId={}, " +
                                    "recordingType={}",
                            candidateId,
                            interviewSessionId,
                            recordingType
                    );

                    int affectedRows =
                            interviewSessionRepository.saveRecordingUrl(
                                    interviewSessionId,
                                    candidateId,
                                    recordingType,
                                    blobUrl,
                                    Instant.now()
                            );

                    InterviewSession updatedSession =
                            requireSession(
                                    candidateId,
                                    interviewSessionId
                            );

                    if (!hasRecording(
                            updatedSession,
                            recordingType
                    )) {

                        throw new InterviewSessionException(
                                InterviewSessionException.Code
                                        .PERSISTENCE_FAILED,
                                "Unable to persist recording reference"
                        );
                    }

                    log.info(
                            "Recording reference persisted. " +
                                    "candidateId={}, interviewSessionId={}, " +
                                    "recordingType={}, affectedRows={}",
                            candidateId,
                            interviewSessionId,
                            recordingType,
                            affectedRows
                    );

                    return interviewSessionMapper.toResponseDto(
                            updatedSession
                    );
                }
        );
    }

    private InterviewSession requireSession(
            String candidateId,
            String interviewSessionId
    ) {

        return interviewSessionRepository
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
    }

    private boolean hasRecording(
            InterviewSession session,
            RecordingType recordingType
    ) {

        String blobUrl = switch (recordingType) {

            case AUDIO -> session.audioBlobUrl();

            case VIDEO -> session.videoBlobUrl();
        };

        return blobUrl != null && !blobUrl.isBlank();
    }

    private boolean isTerminal(InterviewSession session) {

        return session.status() == InterviewStatus.COMPLETED
                || session.status() == InterviewStatus.TERMINATED;
    }

    private void validateUploadWindow(
            InterviewSession session
    ) {

        if (session.startedAt() == null) {

            throw invalidStatus(
                    "Interview has not started"
            );
        }

        switch (session.status()) {

            case STARTED, IN_PROGRESS -> {
                // Recording upload permitted.
            }

            case COMPLETED, TERMINATED -> {

                if (!Instant.now().isBefore(
                        terminalUploadDeadline(session)
                )) {

                    throw invalidStatus(
                            "Recording finalization window has expired"
                    );
                }
            }

            default -> throw invalidStatus(
                    "Recording is unavailable for this interview status"
            );
        }
    }

    private Instant terminalUploadDeadline(
            InterviewSession session
    ) {

        Instant endedAt =
                session.status() == InterviewStatus.COMPLETED
                        ? session.completedAt()
                        : session.terminatedAt();

        if (endedAt == null) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Interview end timestamp is unavailable"
            );
        }

        return endedAt.plus(finalizationWindow);
    }

    private Instant calculateUploadExpiry(
            InterviewSession session
    ) {

        Instant now = Instant.now();

        Instant expiresAt =
                now.plus(uploadUrlLifetime);

        if (isTerminal(session)) {

            Instant deadline =
                    terminalUploadDeadline(session);

            if (deadline.isBefore(expiresAt)) {

                expiresAt = deadline;
            }
        }

        if (!expiresAt.isAfter(now)) {

            throw invalidStatus(
                    "Recording upload window has expired"
            );
        }

        return expiresAt;
    }

    private void validateRecordingSize(
            RecordingType recordingType,
            long sizeBytes
    ) {

        long maximum =
                recordingType == RecordingType.AUDIO
                        ? maxAudioBytes
                        : maxVideoBytes;

        if (sizeBytes <= 0 || sizeBytes > maximum) {

            throw invalidRequest(
                    "Recording size exceeds the allowed limit"
            );
        }
    }

    private void validateEtag(String etag) {

        if (etag == null
                || !etag.matches("\"[A-Za-z0-9]+\"")) {

            throw invalidRequest(
                    "Invalid recording ETag"
            );
        }
    }

    private void validateRequest(Object request) {

        if (request == null
                || !validator.validate(request).isEmpty()) {

            throw invalidRequest(
                    "Invalid recording request"
            );
        }
    }

    private static boolean inValidDuration(Duration value) {

        return value == null
                || value.isNegative()
                || value.isZero()
                || value.compareTo(Duration.ofHours(1)) > 0;
    }

    private <T> T execute(
            String operation,
            String candidateId,
            String interviewSessionId,
            RecordingType recordingType,
            Supplier<T> action
    ) {

        long startedAt = System.nanoTime();

        log.info(
                "Initiating interview recording operation. " +
                        "operation={}, candidateId={}, " +
                        "interviewSessionId={}, recordingType={}",
                operation,
                candidateId,
                interviewSessionId,
                recordingType
        );

        try {

            if (candidateId == null || !candidateId.matches("[0-9a-f]{24}")) {

                throw new AccessDeniedException(
                        "Candidate identity is required"
                );
            }

            if ((interviewSessionId == null || !interviewSessionId.matches("[0-9a-f]{24}"))
                    || recordingType == null) {

                throw invalidRequest(
                        "Interview session ID and recording type are required"
                );
            }

            T response = action.get();

            log.info(
                    "Interview recording operation completed successfully. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, recordingType={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    recordingType,
                    elapsedMillis(startedAt)
            );

            return response;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "Interview recording operation failed. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, recordingType={}, " +
                            "errorCode={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    recordingType,
                    exception.getCode(),
                    elapsedMillis(startedAt)
            );

            throw exception;

        } catch (AccessDeniedException exception) {

            log.warn(
                    "Interview recording access denied. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    elapsedMillis(startedAt)
            );

            throw exception;

        } catch (DataAccessException exception) {

            log.error(
                    "Interview recording database operation failed. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, exceptionType={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startedAt)
            );

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Unable to process interview recording"
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected interview recording failure. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, exceptionType={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startedAt)
            );

            throw exception;
        }
    }

    private InterviewSessionException invalidRequest(
            String message
    ) {

        return new InterviewSessionException(
                InterviewSessionException.Code.INVALID_REQUEST,
                message
        );
    }

    private InterviewSessionException invalidStatus(
            String message
    ) {

        return new InterviewSessionException(
                InterviewSessionException.Code.INVALID_SESSION_STATUS,
                message
        );
    }

    private long elapsedMillis(long startedAt) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startedAt
        );
    }
}