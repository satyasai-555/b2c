package org.welhire.b2c.cv.internal.web.dto;

import java.time.Instant;

public record CvUploadStatusResponse(
        String cvId,
        String uploadStatus,
        String parsingStatus,
        String failureCode,
        Instant uploadedAt,
        Instant completedAt
) {
}