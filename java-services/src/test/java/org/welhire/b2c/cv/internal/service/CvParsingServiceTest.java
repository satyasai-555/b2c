package org.welhire.b2c.cv.internal.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.welhire.b2c.cv.exceptions.CvUploadException;
import org.welhire.b2c.cv.internal.ai.client.CvParsingClient;
import org.welhire.b2c.cv.internal.ai.dto.CvParsingResponse;
import org.welhire.b2c.cv.internal.document.ParsedCvDocument;
import org.welhire.b2c.cv.internal.entity.CvUpload;
import org.welhire.b2c.cv.internal.repository.CvUploadRepository;
import org.welhire.b2c.cv.internal.repository.ParsedCvRepository;
import org.welhire.b2c.cv.internal.storage.AzureCvStorageService;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CvParsingServiceTest {

    private static final String CV_ID = "0123456789abcdef01234567";
    private static final UUID GUEST_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-11-30T00:00:00Z");
    private static final String KEY = "test/cv.pdf";
    private static final String VERSION = "test-version";
    private static final long MAX_BYTES = 1024;
    private static final byte[] BYTES = "abc".getBytes(StandardCharsets.UTF_8);
    private static final String HASH =
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    private final CvUploadRepository uploads = mock(CvUploadRepository.class);
    private final ParsedCvRepository parsed = mock(ParsedCvRepository.class);
    private final AzureCvStorageService storage = mock(AzureCvStorageService.class);
    private final CvParsingClient client = mock(CvParsingClient.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final SimpleTransactionStatus transaction = new SimpleTransactionStatus();
    private final CvParsingResponse response = mock(CvParsingResponse.class);
    private CvUpload upload;
    private CvParsingService service;

    @BeforeEach
    void setUp() {
        upload = reserve();
        upload.markUploaded(VERSION, NOW);
        upload.startParsing(NOW);
        when(uploads.findByCvIdAndGuestId(CV_ID, GUEST_ID)).thenReturn(Optional.of(upload));
        when(uploads.findOwnedUploadForUpdate(CV_ID, GUEST_ID)).thenReturn(Optional.of(upload));
        when(parsed.findByCvIdAndGuestId(CV_ID, GUEST_ID.toString()))
                .thenReturn(Optional.empty());
        when(storage.downloadForParsing(CV_ID, KEY, VERSION, BYTES.length, MAX_BYTES))
                .thenReturn(BYTES.clone());
        when(transactions.getTransaction(any())).thenReturn(transaction);
        service = new CvParsingService(uploads, parsed, storage, client, transactions, MAX_BYTES);
    }

    @Test
    void commitsHashBeforeParsingTheSameBytes() {
        when(client.parse(eq(CV_ID), any())).thenAnswer(invocation -> {
            org.welhire.b2c.cv.internal.ai.dto.CvParsingRequest request = invocation.getArgument(1);
            assertArrayEquals(BYTES, request.file().getInputStream().readAllBytes());
            assertEquals(HASH, upload.getFileHash());
            return response;
        });
        when(parsed.insert(any(ParsedCvDocument.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertSame(response, service.parseAndStore(CV_ID, GUEST_ID).getParsedData());
        var order = inOrder(storage, transactions, uploads, client, parsed);
        order.verify(storage).downloadForParsing(CV_ID, KEY, VERSION, BYTES.length, MAX_BYTES);
        order.verify(transactions).getTransaction(any());
        order.verify(uploads).findOwnedUploadForUpdate(CV_ID, GUEST_ID);
        order.verify(transactions).commit(transaction);
        order.verify(client).parse(eq(CV_ID), any());
        order.verify(parsed).insert(any(ParsedCvDocument.class));
        verify(storage, times(1)).downloadForParsing(CV_ID, KEY, VERSION, BYTES.length, MAX_BYTES);
    }

    @Test
    void commitsHashEvenWhenAiFails() {
        IllegalStateException failure = new IllegalStateException("test AI failure");
        when(client.parse(eq(CV_ID), any())).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.parseAndStore(CV_ID, GUEST_ID)));
        assertEquals(HASH, upload.getFileHash());
        var order = inOrder(transactions, client);
        order.verify(transactions).commit(transaction);
        order.verify(client).parse(eq(CV_ID), any());
        verify(parsed, never()).insert(any(ParsedCvDocument.class));
    }

    @Test
    void doesNotCallAiWhenHashCommitFails() {
        doThrow(new IllegalStateException("test commit failure"))
                .when(transactions).commit(transaction);
        assertThrows(IllegalStateException.class, () -> service.parseAndStore(CV_ID, GUEST_ID));
        verifyNoInteractions(client);
        verify(parsed, never()).insert(any(ParsedCvDocument.class));
    }

    @Test
    void rejectsMissingOwnershipUnderLock() {
        when(uploads.findOwnedUploadForUpdate(CV_ID, GUEST_ID)).thenReturn(Optional.empty());
        CvUploadException error = assertThrows(CvUploadException.class,
                () -> service.parseAndStore(CV_ID, GUEST_ID));
        assertEquals("CV_UPLOAD_NOT_FOUND", error.getCode());
        assertNull(upload.getFileHash());
        verify(transactions).rollback(transaction);
        verifyNoInteractions(client);
    }

    @Test
    void rejectsDifferentHashWithoutReplacingIt() {
        String other = "0".repeat(64);
        upload.recordFileHash(other);
        CvUploadException error = assertThrows(CvUploadException.class,
                () -> service.parseAndStore(CV_ID, GUEST_ID));
        assertEquals("CV_FILE_CHANGED", error.getCode());
        assertEquals(other, upload.getFileHash());
        verify(transactions).rollback(transaction);
        verifyNoInteractions(client);
    }

    @Test
    void existingParsedResultNeedsNoDownloadOrHashTransaction() {
        ParsedCvDocument existing = ParsedCvDocument.create(CV_ID, GUEST_ID, response);
        when(parsed.findByCvIdAndGuestId(CV_ID, GUEST_ID.toString()))
                .thenReturn(Optional.of(existing));
        assertSame(existing, service.parseAndStore(CV_ID, GUEST_ID));
        verifyNoInteractions(storage, transactions, client);
    }

    @Test
    void downloadFailureDoesNotPersistHash() {
        when(storage.downloadForParsing(CV_ID, KEY, VERSION, BYTES.length, MAX_BYTES))
                .thenThrow(new IllegalStateException("test storage failure"));
        assertThrows(IllegalStateException.class, () -> service.parseAndStore(CV_ID, GUEST_ID));
        assertNull(upload.getFileHash());
        verifyNoInteractions(transactions, client);
    }

    @Test
    void hashIsNullableOnReservationAndCannotBeRecordedBeforeParsing() {
        CvUpload reserved = reserve();
        assertNull(reserved.getFileHash());
        assertThrows(IllegalStateException.class, () -> reserved.recordFileHash(HASH));
        reserved.markUploaded(VERSION, NOW);
        assertThrows(IllegalStateException.class, () -> reserved.recordFileHash(HASH));
    }

    @Test
    void rejectsInvalidHashAndAllowsIdenticalHashDuringParsing() {
        assertThrows(IllegalArgumentException.class, () -> upload.recordFileHash(null));
        assertThrows(IllegalArgumentException.class, () -> upload.recordFileHash("abc"));
        assertThrows(IllegalArgumentException.class, () -> upload.recordFileHash("A".repeat(64)));
        upload.recordFileHash(HASH);
        upload.recordFileHash(HASH);
        assertEquals(HASH, upload.getFileHash());
        assertThrows(IllegalStateException.class, () -> upload.recordFileHash("0".repeat(64)));
    }

    private CvUpload reserve() {
        return CvUpload.reserve(UUID.randomUUID(), CV_ID, GUEST_ID, "cv.pdf", "application/pdf",
                BYTES.length, KEY, NOW);
    }
}
