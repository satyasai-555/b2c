package org.welhire.b2c.cv.internal.web.dto;

import org.welhire.b2c.cv.internal.ai.dto.CvParsingResponse;

import java.time.Instant;

public record CompleteCvUploadResponse(
        String cvId,
        String uploadStatus,
        String parsingStatus,
        Instant uploadedAt,
        CvParsingResponse parsedData
) {
}