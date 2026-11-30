package org.welhire.b2c.cv.internal.web.dto;

import java.time.Instant;

public record CvGoalsResponse(
        String cvId,
        String targetRole,
        Integer minExperience,
        Integer maxExperience,
        String preferredLocation,
        Instant updatedAt
) {
}