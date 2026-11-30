package org.welhire.b2c.interview.internal.storage;

import com.azure.core.util.Context;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.models.BlobErrorCode;
import com.azure.storage.blob.models.BlobRequestConditions;
import com.azure.storage.blob.models.BlobStorageException;
import com.azure.storage.blob.models.BlobType;
import com.azure.storage.blob.sas.BlobSasPermission;
import com.azure.storage.blob.sas.BlobServiceSasSignatureValues;
import com.azure.storage.common.sas.SasProtocol;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.welhire.b2c.interview.RecordingType;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.web.dto.RecordingUploadResponseDto;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class AzureInterviewRecordingStorageService {

    private final BlobServiceClient blobServiceClient;
    private final String containerName;
    private final Duration operationTimeout;

    public AzureInterviewRecordingStorageService(

            @Qualifier("cvBlobServiceClient")
            BlobServiceClient blobServiceClient,

            @Value("${app.storage.azure.recording-container}")
            String containerName,

            @Value("${app.storage.azure.operation-timeout}")
            Duration operationTimeout
    ) {

        if (containerName == null || containerName.isBlank()
                || operationTimeout == null
                || operationTimeout.isZero()
                || operationTimeout.isNegative()) {

            throw new IllegalArgumentException(
                    "Invalid recording storage configuration"
            );
        }

        this.blobServiceClient = blobServiceClient;

        this.containerName = containerName;

        this.operationTimeout = operationTimeout;
    }

    public RecordingUploadResponseDto createUploadTarget(
            String interviewSessionId,
            RecordingType recordingType,
            String contentType,
            Instant expiresAt
    ) {

        long startedAt = System.nanoTime();

        log.info(
                "Initiating recording upload authorization. " +
                        "interviewSessionId={}, recordingType={}",
                interviewSessionId,
                recordingType
        );

        try {

            OffsetDateTime startsAt =
                    OffsetDateTime.now(ZoneOffset.UTC)
                            .minusMinutes(5);

            OffsetDateTime expiry =
                    OffsetDateTime.ofInstant(
                            expiresAt,
                            ZoneOffset.UTC
                    );

            var delegationKey =
                    blobServiceClient
                            .getUserDelegationKeyWithResponse(
                                    startsAt,
                                    expiry,
                                    operationTimeout,
                                    Context.NONE
                            )
                            .getValue();

            BlobClient blobClient =
                    getBlobClient(
                            interviewSessionId,
                            recordingType
                    );

            BlobSasPermission permissions =
                    new BlobSasPermission()
                            .setCreatePermission(true)
                            .setWritePermission(true);

            BlobServiceSasSignatureValues signature =
                    new BlobServiceSasSignatureValues(
                            expiry,
                            permissions
                    )
                            .setStartTime(startsAt)
                            .setProtocol(SasProtocol.HTTPS_ONLY);

            String sas =
                    blobClient.generateUserDelegationSas(
                            signature,
                            delegationKey
                    );

            String uploadUrl =
                    requireUnsignedBlobUrl(blobClient)
                            + "?" + sas;

            if (!Instant.now().isBefore(expiresAt)) {

                throw storageFailure();
            }

            log.info(
                    "Recording upload authorization created. " +
                            "interviewSessionId={}, recordingType={}, " +
                            "durationMs={}",
                    interviewSessionId,
                    recordingType,
                    elapsedMillis(startedAt)
            );

            return new RecordingUploadResponseDto(
                    recordingType,
                    uploadUrl,
                    contentType,
                    expiresAt
            );

        } catch (RuntimeException exception) {

            logStorageFailure(
                    "CREATE_UPLOAD_TARGET",
                    interviewSessionId,
                    recordingType,
                    exception,
                    startedAt
            );

            throw storageFailure();
        }
    }

    public String verifyUploadedRecording(
            String interviewSessionId,
            RecordingType recordingType,
            long expectedSizeBytes,
            String expectedEtag
    ) {

        long startedAt = System.nanoTime();

        log.info(
                "Initiating recording verification. " +
                        "interviewSessionId={}, recordingType={}",
                interviewSessionId,
                recordingType
        );

        try {

            BlobClient blobClient =
                    getBlobClient(
                            interviewSessionId,
                            recordingType
                    );

            BlobRequestConditions conditions =
                    new BlobRequestConditions()
                            .setIfMatch(expectedEtag);

            var properties =
                    blobClient.getPropertiesWithResponse(
                            conditions,
                            operationTimeout,
                            Context.NONE
                    ).getValue();

            if (properties.getBlobType() != BlobType.BLOCK_BLOB
                    || properties.getBlobSize() <= 0
                    || properties.getBlobSize() != expectedSizeBytes
                    || !Objects.equals(
                    properties.getETag(),
                    expectedEtag
            )
                    || !recordingType.supportsContentType(
                    properties.getContentType()
            )) {

                throw uploadConflict();
            }

            /*
             * The ETag condition ensures that we create a snapshot
             * of the same blob revision that was verified.
             */
            var snapshotClient =
                    blobClient.createSnapshotWithResponse(
                            null,
                            conditions,
                            operationTimeout,
                            Context.NONE
                    ).getValue();

            String snapshotId =
                    snapshotClient.getSnapshotId();

            if (snapshotId == null || snapshotId.isBlank()) {

                throw storageFailure();
            }

            String permanentUrl =
                    requireUnsignedBlobUrl(blobClient)
                            + "?snapshot="
                            + URLEncoder.encode(
                            snapshotId,
                            StandardCharsets.UTF_8
                    );

            if (permanentUrl.length() > 1024) {

                throw storageFailure();
            }

            log.info(
                    "Recording verified successfully. " +
                            "interviewSessionId={}, recordingType={}, " +
                            "sizeBytes={}, durationMs={}",
                    interviewSessionId,
                    recordingType,
                    properties.getBlobSize(),
                    elapsedMillis(startedAt)
            );

            return permanentUrl;

        } catch (InterviewSessionException exception) {

            logStorageFailure(
                    "VERIFY_RECORDING",
                    interviewSessionId,
                    recordingType,
                    exception,
                    startedAt
            );

            throw exception;

        } catch (BlobStorageException exception) {

            logStorageFailure(
                    "VERIFY_RECORDING",
                    interviewSessionId,
                    recordingType,
                    exception,
                    startedAt
            );

            if (BlobErrorCode.BLOB_NOT_FOUND.equals(
                    exception.getErrorCode()
            ) || exception.getStatusCode() == 412) {

                throw uploadConflict();
            }

            throw storageFailure();

        } catch (RuntimeException exception) {

            logStorageFailure(
                    "VERIFY_RECORDING",
                    interviewSessionId,
                    recordingType,
                    exception,
                    startedAt
            );

            throw storageFailure();
        }
    }

    private BlobClient getBlobClient(
            String interviewSessionId,
            RecordingType recordingType
    ) {

        if (interviewSessionId == null
                || !interviewSessionId.matches("[0-9a-f]{24}")) {
            throw new InterviewSessionException(
                    InterviewSessionException.Code.INVALID_REQUEST,
                    "Invalid interview session ID"
            );
        }

        String objectKey =
                "interviews/"
                        + interviewSessionId
                        + "/"
                        + recordingType.objectName();

        return blobServiceClient
                .getBlobContainerClient(containerName)
                .getBlobClient(objectKey);
    }

    private String requireUnsignedBlobUrl(
            BlobClient blobClient
    ) {

        String url = blobClient.getBlobUrl();

        URI uri = URI.create(url);

        if (uri.getQuery() != null
                || uri.getFragment() != null) {

            throw storageFailure();
        }

        return url;
    }

    private void logStorageFailure(
            String operation,
            String interviewSessionId,
            RecordingType recordingType,
            RuntimeException exception,
            long startedAt
    ) {

        Integer httpStatus =
                exception instanceof BlobStorageException storage
                        ? storage.getStatusCode()
                        : null;

        log.error(
                "Recording storage operation failed. " +
                        "operation={}, interviewSessionId={}, " +
                        "recordingType={}, httpStatus={}, " +
                        "exceptionType={}, durationMs={}",
                operation,
                interviewSessionId,
                recordingType,
                httpStatus,
                exception.getClass().getSimpleName(),
                elapsedMillis(startedAt)
        );
    }

    private InterviewSessionException uploadConflict() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .RECORDING_UPLOAD_CONFLICT,
                "Recording upload is incomplete or has changed"
        );
    }

    private InterviewSessionException storageFailure() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .RECORDING_STORAGE_FAILED,
                "Recording storage is unavailable"
        );
    }

    private long elapsedMillis(long startedAt) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startedAt
        );
    }
}