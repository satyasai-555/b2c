package org.welhire.b2c.cv.internal.storage;

import com.azure.core.util.Context;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.models.*;
import com.azure.storage.blob.options.BlobContainerCreateOptions;
import com.azure.storage.blob.sas.BlobContainerSasPermission;
import com.azure.storage.blob.sas.BlobServiceSasSignatureValues;
import com.azure.storage.common.sas.SasProtocol;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.welhire.b2c.cv.exceptions.CvStorageException;
import org.welhire.b2c.cv.exceptions.CvUploadException;

import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

@Slf4j
@Service
public class AzureCvStorageService {

    private static final String PDF = "application/pdf";

    private static final String DOCX =
            "application/vnd.openxmlformats-officedocument."
                    + "wordprocessingml.document";

    private final BlobServiceClient blobServiceClient;
    private final String containerName;
    private final Duration uploadUrlLifetime;
    private final Duration operationTimeout;
    private final boolean publicAccessEnabled;

    public AzureCvStorageService(
            @Qualifier("cvBlobServiceClient")
            BlobServiceClient blobServiceClient,

            @Value("${app.storage.azure.cv-container}")
            String containerName,

            @Value("${app.storage.azure.upload-url-lifetime}")
            Duration uploadUrlLifetime,

            @Value("${app.storage.azure.operation-timeout}")
            Duration operationTimeout,

            @Value("${app.storage.azure.cv-public-access:false}")
            boolean publicAccessEnabled

    ) {
        this.blobServiceClient = blobServiceClient;
        this.containerName = containerName;
        this.uploadUrlLifetime = uploadUrlLifetime;
        this.operationTimeout = operationTimeout;
        this.publicAccessEnabled = publicAccessEnabled;
    }

    public CvUploadTarget createUploadTarget(
            String cvId,
            String contentType
    ) {
        String objectKey =
                "cvs/" + cvId + "/original." + extensionFor(contentType);

        OffsetDateTime expiresAt =
                OffsetDateTime.now(ZoneOffset.UTC)
                        .plus(uploadUrlLifetime);

        try {
            BlobContainerClient containerClient =
                    getContainerClient(cvId);

            initializeContainer(containerClient);

            BlobContainerSasPermission permissions =
                    new BlobContainerSasPermission()
                            .setCreatePermission(true)
                            .setWritePermission(true)
                            .setListPermission(true)
                            .setReadPermission(true);

            var signature =
                    new BlobServiceSasSignatureValues(
                            expiresAt,
                            permissions
                    ).setProtocol(SasProtocol.HTTPS_ONLY);

            String sas = containerClient.generateSas(signature);

            BlobClient blobClient =
                    containerClient.getBlobClient(objectKey);

            String uploadUrl =
                    blobClient.getBlobUrl() + "?" + sas;

            log.info("CV upload URL generated: cvId={}", cvId);

            return new CvUploadTarget(
                    objectKey,
                    uploadUrl,
                    expiresAt.toInstant(),
                    Map.of(
                            "Content-Type", contentType,
                            "x-ms-blob-type", "BlockBlob"
                    )
            );

        } catch (RuntimeException exception) {
            log.error(
                    "CV upload authorization failed: cvId={}, exceptionType={}",
                    cvId,
                    exception.getClass().getSimpleName()
            );

            throw new CvStorageException();
        }
    }

    public UploadedBlobDetails getUploadedBlobDetails(
            String cvId,
            String objectKey
    ) {
        try {
            var properties = getBlobClient(cvId, objectKey)
                    .getPropertiesWithResponse(
                            null,
                            operationTimeout,
                            Context.NONE
                    )
                    .getValue();

            return new UploadedBlobDetails(
                    properties.getBlobSize(),
                    null
            );

        } catch (BlobStorageException exception) {

            if (BlobErrorCode.BLOB_NOT_FOUND.equals(exception.getErrorCode())) {
                throw new CvUploadException(
                        HttpStatus.CONFLICT,
                        "CV_UPLOAD_NOT_COMPLETE",
                        "The CV file has not finished uploading."
                );
            }

            log.error(
                    "CV verification failed: cvId={}, status={}, errorCode={}",
                    cvId,
                    exception.getStatusCode(),
                    exception.getErrorCode()
            );

            throw new CvStorageException();

        } catch (RuntimeException exception) {
            log.error(
                    "CV verification failed: cvId={}, exceptionType={}",
                    cvId,
                    exception.getClass().getSimpleName()
            );

            throw new CvStorageException();
        }
    }

    public byte[] downloadForParsing(
            String cvId,
            String objectKey,
            String storageVersion,
            long expectedSizeBytes,
            long maxFileBytes
    ) {
        if (expectedSizeBytes <= 0
                || expectedSizeBytes > maxFileBytes
                || expectedSizeBytes > Integer.MAX_VALUE) {

            throw new CvUploadException(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    "INVALID_CV_FILE_SIZE",
                    "The CV file size is invalid."
            );
        }

        try {
            BlobClient blobClient =
                    getBlobClient(cvId, objectKey);

            var properties = blobClient.getPropertiesWithResponse(
                    null,
                    operationTimeout,
                    Context.NONE
            ).getValue();

            if (properties.getBlobSize() != expectedSizeBytes) {
                throw new CvUploadException(
                        HttpStatus.CONFLICT,
                        "CV_FILE_CHANGED",
                        "The stored CV size does not match the completed upload."
                );
            }

            var output = new ByteArrayOutputStream(
                    Math.toIntExact(expectedSizeBytes)
            );

            blobClient.downloadStreamWithResponse(
                    output,
                    new BlobRange(0, expectedSizeBytes),
                    new DownloadRetryOptions().setMaxRetryRequests(0),
                    null,
                    false,
                    operationTimeout,
                    Context.NONE
            );

            if (output.size() != expectedSizeBytes) {
                throw new CvStorageException();
            }

            log.info("CV downloaded for parsing: cvId={}", cvId);

            return output.toByteArray();

        } catch (CvUploadException | CvStorageException exception) {
            throw exception;

        } catch (RuntimeException exception) {
            log.error(
                    "CV download failed: cvId={}, exceptionType={}",
                    cvId,
                    exception.getClass().getSimpleName()
            );

            throw new CvStorageException();
        }
    }

    private BlobContainerClient getContainerClient(String cvId) {
        return blobServiceClient.getBlobContainerClient(
                containerName + "-" + cvId
        );
    }

    private BlobClient getBlobClient(
            String cvId,
            String objectKey
    ) {
        return getContainerClient(cvId).getBlobClient(objectKey);
    }

    private String extensionFor(String contentType) {
        if (PDF.equals(contentType)) {
            return "pdf";
        }

        if (DOCX.equals(contentType)) {
            return "docx";
        }

        throw new IllegalArgumentException(
                "Only PDF and DOCX content types are supported"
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