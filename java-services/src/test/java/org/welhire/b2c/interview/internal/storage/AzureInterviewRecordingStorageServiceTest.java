package org.welhire.b2c.interview.internal.storage;

import org.bson.types.ObjectId;
import com.azure.core.http.rest.Response;
import com.azure.core.util.Context;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.models.BlobProperties;
import com.azure.storage.blob.models.BlobRequestConditions;
import com.azure.storage.blob.models.BlobType;
import com.azure.storage.blob.models.UserDelegationKey;
import com.azure.storage.blob.sas.BlobServiceSasSignatureValues;
import com.azure.storage.blob.specialized.BlobClientBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.welhire.b2c.interview.RecordingType;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AzureInterviewRecordingStorageServiceTest {

    private static final String INTERVIEW_SESSION_ID =
            new ObjectId().toHexString();

    private static final String CONTAINER =
            "interview-recordings";

    private static final String OBJECT_KEY =
            "interviews/" + INTERVIEW_SESSION_ID + "/video";

    private static final String BLOB_URL =
            "https://example.invalid/"
                    + CONTAINER + "/" + OBJECT_KEY;

    private static final String ETAG =
            "\"0x8DE123456789ABC\"";

    private static final String SNAPSHOT_ID =
            "2026-11-28T06:15:00.0000000Z";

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
    private BlobClientBase snapshotClient;

    @Mock
    private UserDelegationKey delegationKey;

    @Mock
    private Response<UserDelegationKey> delegationKeyResponse;

    @Mock
    private Response<BlobProperties> propertiesResponse;

    @Mock
    private Response<BlobClientBase> snapshotResponse;

    private AzureInterviewRecordingStorageService storageService;

    @BeforeEach
    void setUp() {

        storageService =
                new AzureInterviewRecordingStorageService(
                        blobServiceClient,
                        CONTAINER,
                        TIMEOUT
                );

        when(blobServiceClient.getBlobContainerClient(
                CONTAINER
        )).thenReturn(blobContainerClient);

        when(blobContainerClient.getBlobClient(
                OBJECT_KEY
        )).thenReturn(blobClient);
    }

    @Test
    void shouldGenerateUploadAuthorization() {

        Instant expiresAt =
                Instant.now().plusSeconds(600);

        when(blobServiceClient.getUserDelegationKeyWithResponse(
                any(OffsetDateTime.class),
                any(OffsetDateTime.class),
                eq(TIMEOUT),
                eq(Context.NONE)
        )).thenReturn(delegationKeyResponse);

        when(delegationKeyResponse.getValue())
                .thenReturn(delegationKey);

        when(blobClient.generateUserDelegationSas(
                any(BlobServiceSasSignatureValues.class),
                eq(delegationKey)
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

        assertEquals(
                BLOB_URL + "?test-sas",
                response.uploadUrl()
        );

        assertEquals(
                RecordingType.VIDEO,
                response.recordingType()
        );

        assertEquals(expiresAt, response.expiresAt());

        assertEquals(
                "video/webm",
                response.contentType()
        );

        assertFalse(
                response.toString().contains("test-sas")
        );
    }

    @Test
    void shouldReturnVerifiedSnapshotUrl() {

        stubProperties();

        when(blobProperties.getBlobType())
                .thenReturn(BlobType.BLOCK_BLOB);

        when(blobProperties.getBlobSize())
                .thenReturn(SIZE_BYTES);

        when(blobProperties.getETag())
                .thenReturn(ETAG);

        when(blobProperties.getContentType())
                .thenReturn("video/webm");

        when(blobClient.createSnapshotWithResponse(
                isNull(),
                any(BlobRequestConditions.class),
                eq(TIMEOUT),
                eq(Context.NONE)
        )).thenReturn(snapshotResponse);

        when(snapshotResponse.getValue())
                .thenReturn(snapshotClient);

        when(snapshotClient.getSnapshotId())
                .thenReturn(SNAPSHOT_ID);

        when(blobClient.getBlobUrl())
                .thenReturn(BLOB_URL);

        String result =
                storageService.verifyUploadedRecording(
                        INTERVIEW_SESSION_ID,
                        RecordingType.VIDEO,
                        SIZE_BYTES,
                        ETAG
                );

        assertEquals(
                BLOB_URL
                        + "?snapshot="
                        + "2026-11-28T06%3A15%3A00.0000000Z",
                result
        );

        assertFalse(result.contains("sig="));

        verify(blobClient)
                .getPropertiesWithResponse(
                        argThat(conditions ->
                                ETAG.equals(
                                        conditions.getIfMatch()
                                )
                        ),
                        eq(TIMEOUT),
                        eq(Context.NONE)
                );

        verify(blobClient)
                .createSnapshotWithResponse(
                        isNull(),
                        argThat(conditions ->
                                ETAG.equals(
                                        conditions.getIfMatch()
                                )
                        ),
                        eq(TIMEOUT),
                        eq(Context.NONE)
                );
    }

    @Test
    void shouldRejectRecordingSizeMismatch() {

        stubProperties();

        when(blobProperties.getBlobType())
                .thenReturn(BlobType.BLOCK_BLOB);

        when(blobProperties.getBlobSize())
                .thenReturn(SIZE_BYTES + 1);

        assertUploadConflict();

        verifyNoSnapshotCreation();
    }

    @Test
    void shouldRejectRecordingEtagMismatch() {

        stubProperties();

        when(blobProperties.getBlobType())
                .thenReturn(BlobType.BLOCK_BLOB);

        when(blobProperties.getBlobSize())
                .thenReturn(SIZE_BYTES);

        when(blobProperties.getETag())
                .thenReturn("\"0xDIFFERENT\"");

        assertUploadConflict();

        verifyNoSnapshotCreation();
    }

    @Test
    void shouldRejectRecordingContentTypeMismatch() {

        stubProperties();

        when(blobProperties.getBlobType())
                .thenReturn(BlobType.BLOCK_BLOB);

        when(blobProperties.getBlobSize())
                .thenReturn(SIZE_BYTES);

        when(blobProperties.getETag())
                .thenReturn(ETAG);

        when(blobProperties.getContentType())
                .thenReturn("audio/webm");

        assertUploadConflict();

        verifyNoSnapshotCreation();
    }

    private void stubProperties() {

        when(blobClient.getPropertiesWithResponse(
                any(BlobRequestConditions.class),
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
                        ETAG
                )
        );

        assertEquals(
                InterviewSessionException.Code
                        .RECORDING_UPLOAD_CONFLICT,
                exception.getCode()
        );
    }

    private void verifyNoSnapshotCreation() {

        verify(blobClient, never())
                .createSnapshotWithResponse(
                        isNull(),
                        any(BlobRequestConditions.class),
                        eq(TIMEOUT),
                        eq(Context.NONE)
                );
    }
}