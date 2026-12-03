package org.welhire.b2c.interview.internal.storage;

import com.azure.core.util.Context;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.models.BlobErrorCode;
import com.azure.storage.blob.models.BlobStorageException;
import com.azure.storage.blob.models.PublicAccessType;
import com.azure.storage.blob.options.BlobContainerCreateOptions;
import com.azure.storage.blob.sas.BlobContainerSasPermission;
import com.azure.storage.blob.sas.BlobServiceSasSignatureValues;
import com.azure.storage.common.sas.SasProtocol;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.welhire.b2c.interview.RecordingType;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.web.dto.RecordingUploadResponseDto;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Slf4j
@Service
public class AzureInterviewRecordingStorageService {

    private final BlobServiceClient blobServiceClient;
    private final String containerName;
    private final Duration operationTimeout;
    private final boolean publicAccessEnabled;

    public AzureInterviewRecordingStorageService(
            @Qualifier("cvBlobServiceClient")
            BlobServiceClient blobServiceClient,

            @Value("${app.storage.azure.recording-container}")
            String containerName,

            @Value("${app.storage.azure.operation-timeout}")
            Duration operationTimeout,

            @Value("${app.storage.azure.recording-public-access:false}")
            boolean publicAccessEnabled
    ) {
        this.blobServiceClient = blobServiceClient;
        this.containerName = containerName;
        this.operationTimeout = operationTimeout;
        this.publicAccessEnabled = publicAccessEnabled;
    }

    public RecordingUploadResponseDto createUploadTarget(
            String interviewSessionId,
            RecordingType recordingType,
            String contentType,
            Instant expiresAt
    ) {
        try {
            BlobContainerClient containerClient =
                    getContainerClient(interviewSessionId);

            initializeContainer(containerClient);

            OffsetDateTime expiry =
                    OffsetDateTime.ofInstant(
                            expiresAt,
                            ZoneOffset.UTC
                    );

            BlobContainerSasPermission permissions =
                    new BlobContainerSasPermission()
                            .setCreatePermission(true)
                            .setWritePermission(true)
                            .setListPermission(true)
                            .setReadPermission(true);

            var signature =
                    new BlobServiceSasSignatureValues(
                            expiry,
                            permissions
                    ).setProtocol(SasProtocol.HTTPS_ONLY);

            String sas = containerClient.generateSas(signature);

            BlobClient blobClient =
                    containerClient.getBlobClient(
                            recordingType.objectName()
                    );

            String uploadUrl =
                    blobClient.getBlobUrl() + "?" + sas;

            log.info(
                    "Recording upload URL generated: sessionId={}, type={}",
                    interviewSessionId,
                    recordingType
            );

            return new RecordingUploadResponseDto(
                    recordingType,
                    uploadUrl,
                    contentType,
                    expiresAt
            );

        } catch (InterviewSessionException exception) {
            throw exception;

        } catch (RuntimeException exception) {
            log.error(
                    "Recording upload authorization failed: sessionId={}, "
                            + "type={}, exceptionType={}",
                    interviewSessionId,
                    recordingType,
                    exception.getClass().getSimpleName()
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
        try {
            BlobClient blobClient =
                    getBlobClient(
                            interviewSessionId,
                            recordingType
                    );

            var properties =
                    blobClient.getPropertiesWithResponse(
                            null,
                            operationTimeout,
                            Context.NONE
                    ).getValue();

            if (properties.getBlobSize() <= 0
                    || properties.getBlobSize() != expectedSizeBytes
                    || !recordingType.supportsContentType(
                    properties.getContentType()
            )) {

                throw uploadConflict();
            }

            log.info(
                    "Recording verified: sessionId={}, type={}, sizeBytes={}",
                    interviewSessionId,
                    recordingType,
                    properties.getBlobSize()
            );

            return blobClient.getBlobUrl();

        } catch (InterviewSessionException exception) {
            throw exception;

        } catch (BlobStorageException exception) {

            if (BlobErrorCode.BLOB_NOT_FOUND.equals(exception.getErrorCode())) {
                throw uploadConflict();
            }

            log.error(
                    "Recording verification failed: sessionId={}, type={}, "
                            + "status={}, errorCode={}",
                    interviewSessionId,
                    recordingType,
                    exception.getStatusCode(),
                    exception.getErrorCode()
            );

            throw storageFailure();

        } catch (RuntimeException exception) {
            log.error(
                    "Recording verification failed: sessionId={}, "
                            + "type={}, exceptionType={}",
                    interviewSessionId,
                    recordingType,
                    exception.getClass().getSimpleName()
            );

            throw storageFailure();
        }
    }

    private BlobContainerClient getContainerClient(
            String interviewSessionId
    ) {
        if (interviewSessionId == null
                || !interviewSessionId.matches("[0-9a-f]{24}")) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.INVALID_REQUEST,
                    "Invalid interview session ID"
            );
        }

        return blobServiceClient.getBlobContainerClient(
                containerName + "-" + interviewSessionId
        );
    }

    private BlobClient getBlobClient(
            String interviewSessionId,
            RecordingType recordingType
    ) {
        return getContainerClient(interviewSessionId)
                .getBlobClient(recordingType.objectName());
    }

    private InterviewSessionException uploadConflict() {
        return new InterviewSessionException(
                InterviewSessionException.Code.RECORDING_UPLOAD_CONFLICT,
                "Recording upload is incomplete or has changed"
        );
    }

    private InterviewSessionException storageFailure() {
        return new InterviewSessionException(
                InterviewSessionException.Code.RECORDING_STORAGE_FAILED,
                "Recording storage is unavailable"
        );
    }

    private void initializeContainer(
            BlobContainerClient containerClient
    ) {
        var options = new BlobContainerCreateOptions();

        if (publicAccessEnabled) {
            options.setPublicAccessType(PublicAccessType.BLOB);
        }

        boolean created = containerClient
                .createIfNotExistsWithResponse(
                        options,
                        operationTimeout,
                        Context.NONE
                )
                .getValue();

        if (!created && publicAccessEnabled) {
            var accessPolicies = containerClient
                    .getAccessPolicyWithResponse(
                            null,
                            operationTimeout,
                            Context.NONE
                    )
                    .getValue();

            containerClient.setAccessPolicyWithResponse(
                    PublicAccessType.BLOB,
                    accessPolicies.getIdentifiers(),
                    null,
                    operationTimeout,
                    Context.NONE
            );
        }
    }
}