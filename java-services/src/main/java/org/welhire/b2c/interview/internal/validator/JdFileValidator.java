package org.welhire.b2c.interview.internal.validator;

import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.welhire.b2c.interview.exceptions.JdParsingException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Slf4j
@Component
public class JdFileValidator {

    private static final long MAX_FILE_SIZE =
            5L * 1024 * 1024;

    private static final long MAX_UNCOMPRESSED_SIZE =
            50L * 1024 * 1024;

    private static final int MAX_ZIP_ENTRIES = 1000;

    private static final String PDF_CONTENT_TYPE =
            "application/pdf";

    private static final String DOCX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private static final String GENERIC_CONTENT_TYPE =
            "application/octet-stream";

    public Resource validateAndPrepare(MultipartFile file) {

        long startTime = System.nanoTime();

        log.info("Initiating JD file validation");

        try {

            validateFilePresenceAndSize(file);

            String extension = resolveExtension(
                    file.getOriginalFilename()
            );

            log.debug(
                    "JD file extension validated. extension={}",
                    extension
            );

            validateContentType(
                    file.getContentType(),
                    extension
            );

            log.debug("JD file content type validated");

            byte[] fileBytes = file.getBytes();

            validateFileBytes(fileBytes);

            log.debug(
                    "JD file content loaded successfully. sizeBytes={}",
                    fileBytes.length
            );

            if ("pdf".equals(extension)) {

                validatePdf(fileBytes);

            } else {

                validateDocx(fileBytes);
            }

            log.debug(
                    "JD file format verification completed. extension={}",
                    extension
            );

            Resource resource =
                    createResource(fileBytes, extension);

            log.info(
                    "JD file validation completed successfully. " +
                            "extension={}, sizeBytes={}, durationMs={}",
                    extension,
                    fileBytes.length,
                    elapsedMillis(startTime)
            );

            return resource;

        } catch (JdParsingException exception) {

            log.warn(
                    "JD file validation rejected. " +
                            "errorCode={}, durationMs={}",
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (IOException exception) {

            log.error(
                    "Unable to read JD file. " +
                            "exceptionType={}, durationMs={}",
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_FILE,
                    "Unable to read job description file",
                    exception
            );
        }
    }

    private void validateFilePresenceAndSize(
            MultipartFile file
    ) {

        log.debug("Validating JD file presence and size");

        if (file == null || file.isEmpty()) {

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_FILE,
                    "Job description file is required"
            );
        }

        if (file.getSize() > MAX_FILE_SIZE) {

            throw new JdParsingException(
                    JdParsingException.Code.FILE_SIZE_EXCEEDED,
                    "Job description file must not exceed 5 MB"
            );
        }

        log.debug(
                "JD file presence and size validated. sizeBytes={}",
                file.getSize()
        );
    }

    private String resolveExtension(String filename) {

        if (filename == null || filename.isBlank()) {

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_FILE,
                    "Job description filename is required"
            );
        }

        String normalizedFilename =
                filename.toLowerCase(Locale.ROOT);

        if (normalizedFilename.endsWith(".pdf")) {
            return "pdf";
        }

        if (normalizedFilename.endsWith(".docx")) {
            return "docx";
        }

        throw new JdParsingException(
                JdParsingException.Code.UNSUPPORTED_FILE_TYPE,
                "Only PDF and DOCX files are supported"
        );
    }

    private void validateContentType(
            String contentType,
            String extension
    ) {

        log.debug("Validating JD file content type");

        if (contentType == null || contentType.isBlank()) {

            log.debug(
                    "JD file content type unavailable. " +
                            "Proceeding with binary format verification"
            );

            return;
        }

        String normalizedContentType =
                contentType.split(";", 2)[0]
                        .trim()
                        .toLowerCase(Locale.ROOT);

        if (GENERIC_CONTENT_TYPE.equals(normalizedContentType)) {

            log.debug(
                    "Generic JD file content type received. " +
                            "Proceeding with binary format verification"
            );

            return;
        }

        String expectedContentType =
                "pdf".equals(extension)
                        ? PDF_CONTENT_TYPE
                        : DOCX_CONTENT_TYPE;

        if (!expectedContentType.equals(normalizedContentType)) {

            throw new JdParsingException(
                    JdParsingException.Code.UNSUPPORTED_FILE_TYPE,
                    "File content type does not match the supported file format"
            );
        }
    }

    private void validateFileBytes(byte[] fileBytes) {

        if (fileBytes.length == 0) {

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_FILE,
                    "Job description file is empty"
            );
        }

        if (fileBytes.length > MAX_FILE_SIZE) {

            throw new JdParsingException(
                    JdParsingException.Code.FILE_SIZE_EXCEEDED,
                    "Job description file must not exceed 5 MB"
            );
        }
    }

    private void validatePdf(byte[] fileBytes) {

        log.debug("Initiating PDF format verification");

        if (fileBytes.length < 5) {
            throw invalidPdf();
        }

        String header = new String(
                fileBytes,
                0,
                5,
                StandardCharsets.US_ASCII
        );

        if (!"%PDF-".equals(header)) {
            throw invalidPdf();
        }

        int tailLength = Math.min(
                fileBytes.length,
                1024
        );

        String tail = new String(
                fileBytes,
                fileBytes.length - tailLength,
                tailLength,
                StandardCharsets.ISO_8859_1
        );

        if (!tail.contains("%%EOF")) {
            throw invalidPdf();
        }

        log.debug("PDF format verification completed successfully");
    }

    private void validateDocx(byte[] fileBytes) {

        log.debug("Initiating DOCX format verification");

        boolean hasContentTypes = false;
        boolean hasRelationships = false;
        boolean hasWordDocument = false;

        int entryCount = 0;
        long totalUncompressedSize = 0;

        byte[] buffer = new byte[8192];

        try (ZipInputStream zipInputStream =
                     new ZipInputStream(
                             new ByteArrayInputStream(fileBytes)
                     )) {

            ZipEntry entry;

            while ((entry = zipInputStream.getNextEntry()) != null) {

                entryCount++;

                if (entryCount > MAX_ZIP_ENTRIES) {

                    throw new JdParsingException(
                            JdParsingException.Code.INVALID_FILE,
                            "DOCX file contains too many archive entries"
                    );
                }

                if (!entry.isDirectory()) {

                    switch (entry.getName()) {

                        case "[Content_Types].xml" ->
                                hasContentTypes = true;

                        case "_rels/.rels" ->
                                hasRelationships = true;

                        case "word/document.xml" ->
                                hasWordDocument = true;

                        default -> {
                            // Other DOCX entries are permitted.
                        }
                    }
                }

                int bytesRead;

                while ((bytesRead =
                        zipInputStream.read(buffer)) != -1) {

                    totalUncompressedSize += bytesRead;

                    if (totalUncompressedSize
                            > MAX_UNCOMPRESSED_SIZE) {

                        throw new JdParsingException(
                                JdParsingException.Code.INVALID_FILE,
                                "DOCX file exceeds safe decompression limits"
                        );
                    }
                }

                zipInputStream.closeEntry();
            }

        } catch (IOException | IllegalArgumentException exception) {

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_FILE,
                    "Invalid or corrupted DOCX document",
                    exception
            );
        }

        if (!hasContentTypes
                || !hasRelationships
                || !hasWordDocument) {

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_FILE,
                    "File does not contain a valid DOCX document structure"
            );
        }

        log.debug(
                "DOCX format verification completed successfully. " +
                        "entryCount={}, uncompressedSizeBytes={}",
                entryCount,
                totalUncompressedSize
        );
    }

    private Resource createResource(
            byte[] fileBytes,
            String extension
    ) {

        log.debug("Preparing validated JD file resource");

        return new ByteArrayResource(fileBytes) {

            @Override
            public @NonNull String getFilename() {

                return "job-description." + extension;
            }
        };
    }

    private JdParsingException invalidPdf() {

        return new JdParsingException(
                JdParsingException.Code.INVALID_FILE,
                "Invalid or corrupted PDF document"
        );
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}