package org.welhire.b2c.cv.internal.web.dto;

import java.time.Instant;
import java.util.UUID;

public record CvClaimTokenResponse(
        UUID cvId,
        String claimToken,
        Instant expiresAt
) {
}