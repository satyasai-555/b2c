package org.welhire.b2c.cv.internal.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.welhire.b2c.cv.exceptions.CvUploadException;
import org.welhire.b2c.cv.internal.ai.client.CvParsingClient;
import org.welhire.b2c.cv.internal.ai.dto.CvParsingRequest;
import org.welhire.b2c.cv.internal.ai.dto.CvParsingResponse;
import org.welhire.b2c.cv.internal.document.ParsedCvDocument;
import org.welhire.b2c.cv.internal.domain.CvUploadStatus;
import org.welhire.b2c.cv.internal.domain.CvParsingStatus;
import org.welhire.b2c.cv.internal.entity.CvUpload;
import org.welhire.b2c.cv.internal.repository.CvUploadRepository;
import org.welhire.b2c.cv.internal.repository.ParsedCvRepository;
import org.welhire.b2c.cv.internal.storage.AzureCvStorageService;

import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@ConditionalOnProperty(
        prefix = "integrations.ai.cv-parsing",
        name = "enabled",
        havingValue = "true"
)
public class CvParsingService {

    private final CvUploadRepository uploadRepository;
    private final ParsedCvRepository parsedCvRepository;
    private final AzureCvStorageService storageService;
    private final CvParsingClient parsingClient;
    private final long maxFileBytes;
    private final TransactionTemplate transactionTemplate;

    public CvParsingService(
            CvUploadRepository uploadRepository,
            ParsedCvRepository parsedCvRepository,
            AzureCvStorageService storageService,
            CvParsingClient parsingClient,
            PlatformTransactionManager transactionManager,
            @Value("${app.cv.max-file-bytes}") long maxFileBytes
    ) {
        if (maxFileBytes <= 0 || maxFileBytes > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(
                    "Maximum CV file size is invalid."
            );
        }

        this.uploadRepository = uploadRepository;
        this.parsedCvRepository = parsedCvRepository;
        this.storageService = storageService;
        this.parsingClient = parsingClient;
        this.maxFileBytes = maxFileBytes;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public ParsedCvDocument parseAndStore(
            String cvId,
            UUID guestId
    ) {
        Objects.requireNonNull(cvId);
        Objects.requireNonNull(guestId);

        long startedAt = System.nanoTime();

        var upload = uploadRepository
                .findByCvIdAndGuestId(cvId, guestId)
                .orElseThrow(() -> new CvUploadException(
                        HttpStatus.NOT_FOUND,
                        "CV_UPLOAD_NOT_FOUND",
                        "CV upload was not found."
                ));

        // Reuse an already persisted result during recovery.
        var existing = parsedCvRepository.findByCvIdAndGuestId(
                cvId,
                guestId.toString()
        );

        if (existing.isPresent()) {
            log.info(
                    "Existing parsed CV reused: cvId={}, guestId={}",
                    cvId,
                    guestId
            );

            return existing.get();
        }

        if (upload.getCvUploadStatus() != CvUploadStatus.UPLOADED) {
            throw new CvUploadException(
                    HttpStatus.CONFLICT,
                    "CV_UPLOAD_NOT_COMPLETE",
                    "Complete the CV upload before parsing."
            );
        }

        log.info(
                "CV parsing started: cvId={}, guestId={}",
                cvId,
                guestId
        );

        byte[] fileBytes = storageService.downloadForParsing(
                cvId,
                upload.getObjectKey(),
                upload.getStorageVersion(),
                upload.getExpectedSizeBytes(),
                maxFileBytes
        );

        // Persist the digest of the exact bytes passed to AI, before the AI call.
        // The completion service invokes this method outside its transaction.
        persistFileHash(upload, CvFileHash.sha256(fileBytes));

        CvParsingResponse response = parsingClient.parse(
                cvId,
                new CvParsingRequest(
                        new ByteArrayResource(fileBytes),
                        upload.getOriginalFileName(),
                        upload.getDeclaredContentType()
                )
        );

        // The existing client must validate the AI response before returning.
        Objects.requireNonNull(
                response,
                "CV parsing client returned no response."
        );

        var document = ParsedCvDocument.create(
                cvId,
                guestId,
                response
        );

        try {
            ParsedCvDocument stored = parsedCvRepository.insert(document);

            log.info(
                    "CV parsing result stored: cvId={}, guestId={}, durationMs={}",
                    cvId,
                    guestId,
                    (System.nanoTime() - startedAt) / 1_000_000
            );

            return stored;

        } catch (DuplicateKeyException exception) {
            // Another execution may have stored the same CV meanwhile.
            var stored = parsedCvRepository.findByCvIdAndGuestId(
                    cvId,
                    guestId.toString()
            );

            if (stored.isEmpty()) {
                throw exception;
            }

            log.info(
                    "Concurrent CV parsing result reused: cvId={}",
                    cvId
            );

            return stored.get();
        }
    }

    private void persistFileHash(CvUpload upload, String fileHash) {
        transactionTemplate.executeWithoutResult(status -> {
            CvUpload current = uploadRepository
                    .findOwnedUploadForUpdate(upload.getCvId(), upload.getGuestId())
                    .orElseThrow(() -> new CvUploadException(
                            HttpStatus.NOT_FOUND,
                            "CV_UPLOAD_NOT_FOUND",
                            "CV upload was not found."
                    ));

            if (current.getCvUploadStatus() != CvUploadStatus.UPLOADED
                    || current.getParsingStatus() != CvParsingStatus.PROCESSING) {
                throw new CvUploadException(
                        HttpStatus.CONFLICT,
                        "INVALID_CV_UPLOAD_STATE",
                        "The CV is not available for parsing."
                );
            }

            if (!Objects.equals(current.getObjectKey(), upload.getObjectKey())
                    || !Objects.equals(current.getStorageVersion(), upload.getStorageVersion())
                    || current.getExpectedSizeBytes() != upload.getExpectedSizeBytes()
                    || (current.getFileHash() != null
                    && !current.getFileHash().equals(fileHash))) {
                throw new CvUploadException(
                        HttpStatus.CONFLICT,
                        "CV_FILE_CHANGED",
                        "The stored CV does not match the completed upload."
                );
            }

            // Managed JPA entity: dirty checking persists the hash at commit.
            current.recordFileHash(fileHash);
        });
    }
}
