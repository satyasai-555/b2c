package org.welhire.b2c.interview.internal.web.dto;

import org.welhire.b2c.interview.RecordingType;

import java.time.Instant;

public record RecordingUploadResponseDto(
        RecordingType recordingType,
        String uploadUrl,
        String contentType,
        Instant expiresAt
) {

    @Override
    public String toString() {
        return "RecordingUploadResponseDto[" +
                "recordingType=" + recordingType +
                ", uploadUrl=[REDACTED]" +
                ", contentType=" + contentType +
                ", expiresAt=" + expiresAt +
                "]";
    }
}