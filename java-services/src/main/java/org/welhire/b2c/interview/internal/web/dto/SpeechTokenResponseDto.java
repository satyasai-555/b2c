package org.welhire.b2c.interview.internal.web.dto;

import java.time.Instant;

public record SpeechTokenResponseDto(
        String token,
        String region,
        Instant expiresAt,
        Instant refreshAfter

) {

    @Override
    public String toString() {

        return "SpeechTokenResponseDto[" +
                "token=[REDACTED], " +
                "region=" + region +
                ", expiresAt=" + expiresAt +
                ", refreshAfter=" + refreshAfter +
                "]";
    }
}