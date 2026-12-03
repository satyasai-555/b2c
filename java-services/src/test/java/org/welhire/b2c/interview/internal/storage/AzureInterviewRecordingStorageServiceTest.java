package org.welhire.b2c.interview.internal.storage;

import com.azure.core.http.rest.Response;
import com.azure.core.util.Context;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.models.BlobProperties;
import com.azure.storage.blob.options.BlobContainerCreateOptions;
import com.azure.storage.blob.sas.BlobServiceSasSignatureValues;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.welhire.b2c.interview.RecordingType;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AzureInterviewRecordingStorageServiceTest {

    private static final String INTERVIEW_SESSION_ID =
            new ObjectId().toHexString();

    private static final String CONTAINER =
            "interview-recordings";

    private static final String ISOLATED_CONTAINER =
            CONTAINER + "-" + INTERVIEW_SESSION_ID;

    private static final String OBJECT_KEY =
            RecordingType.VIDEO.objectName();

    private static final String BLOB_URL =
            "https://example.invalid/"
                    + ISOLATED_CONTAINER
                    + "/"
                    + OBJECT_KEY;

    private static final long SIZE_BYTES = 1000000L;

    private static final Duration TIMEOUT =
            Duration.ofSeconds(10);

    @Mock
    private BlobServiceClient blobServiceClient;

    @Mock
    private BlobContainerClient blobContainerClient;

    @Mock
    private BlobClient blobClient;

    @Mock
    private BlobProperties blobProperties;

    @Mock
    private Response<BlobProperties> propertiesResponse;

    @Mock
    private Response<Boolean> containerCreationResponse;

    private AzureInterviewRecordingStorageService storageService;

    @BeforeEach
    void setUp() {

        storageService =
                new AzureInterviewRecordingStorageService(
                        blobServiceClient,
                        CONTAINER,
                        TIMEOUT,
                        false
                );

        when(blobServiceClient.getBlobContainerClient(
                ISOLATED_CONTAINER
        )).thenReturn(blobContainerClient);

        when(blobContainerClient.getBlobClient(
                OBJECT_KEY
        )).thenReturn(blobClient);
    }

    @Test
    void shouldGenerateUploadAuthorization() {

        Instant expiresAt =
                Instant.now().plusSeconds(7200);

        when(blobContainerClient.createIfNotExistsWithResponse(
                any(BlobContainerCreateOptions.class),
                eq(TIMEOUT),
                eq(Context.NONE)
        )).thenReturn(containerCreationResponse);

        when(containerCreationResponse.getValue())
                .thenReturn(true);

        when(blobContainerClient.generateSas(
                any(BlobServiceSasSignatureValues.class)
        )).thenReturn("test-sas");

        when(blobClient.getBlobUrl())
                .thenReturn(BLOB_URL);

        var response =
                storageService.createUploadTarget(
                        INTERVIEW_SESSION_ID,
                        RecordingType.VIDEO,
                        "video/webm",
                        expiresAt
                );

        assertNotNull(response);

        assertEquals(
                BLOB_URL + "?test-sas",
                response.uploadUrl()
        );

        assertEquals(
                RecordingType.VIDEO,
                response.recordingType()
        );

        assertEquals(
                expiresAt,
                response.expiresAt()
        );

        assertEquals(
                "video/webm",
                response.contentType()
        );

        assertFalse(
                response.toString().contains("test-sas")
        );

        verify(blobContainerClient)
                .createIfNotExistsWithResponse(
                        any(BlobContainerCreateOptions.class),
                        eq(TIMEOUT),
                        eq(Context.NONE)
                );

        verify(blobContainerClient).generateSas(
                any(BlobServiceSasSignatureValues.class)
        );

        verify(blobContainerClient, never())
                .setAccessPolicyWithResponse(
                        any(),
                        any(),
                        any(),
                        any(),
                        any()
                );
    }

    @Test
    void shouldReturnVerifiedBlobUrl() {

        stubProperties();

        when(blobProperties.getBlobSize())
                .thenReturn(SIZE_BYTES);

        when(blobProperties.getContentType())
                .thenReturn("video/webm");

        when(blobClient.getBlobUrl())
                .thenReturn(BLOB_URL);

        String result =
                storageService.verifyUploadedRecording(
                        INTERVIEW_SESSION_ID,
                        RecordingType.VIDEO,
                        SIZE_BYTES,
                        null
                );

        assertEquals(BLOB_URL, result);

        assertFalse(result.contains("sig="));

        verify(blobClient).getPropertiesWithResponse(
                isNull(),
                eq(TIMEOUT),
                eq(Context.NONE)
        );
    }

    @Test
    void shouldRejectRecordingSizeMismatch() {

        stubProperties();

        when(blobProperties.getBlobSize())
                .thenReturn(SIZE_BYTES + 1);

        assertUploadConflict();
    }

    @Test
    void shouldRejectEmptyRecording() {

        stubProperties();

        when(blobProperties.getBlobSize())
                .thenReturn(0L);

        assertUploadConflict();
    }

    @Test
    void shouldRejectRecordingContentTypeMismatch() {

        stubProperties();

        when(blobProperties.getBlobSize())
                .thenReturn(SIZE_BYTES);

        when(blobProperties.getContentType())
                .thenReturn("audio/webm");

        assertUploadConflict();
    }

    private void stubProperties() {

        when(blobClient.getPropertiesWithResponse(
                isNull(),
                eq(TIMEOUT),
                eq(Context.NONE)
        )).thenReturn(propertiesResponse);

        when(propertiesResponse.getValue())
                .thenReturn(blobProperties);
    }

    private void assertUploadConflict() {

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                () -> storageService.verifyUploadedRecording(
                        INTERVIEW_SESSION_ID,
                        RecordingType.VIDEO,
                        SIZE_BYTES,
                        null
                )
        );

        assertEquals(
                InterviewSessionException.Code
                        .RECORDING_UPLOAD_CONFLICT,
                exception.getCode()
        );
    }
}