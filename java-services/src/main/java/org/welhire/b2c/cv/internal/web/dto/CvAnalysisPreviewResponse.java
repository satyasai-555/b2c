package org.welhire.b2c.cv.internal.web.dto;

import java.math.BigDecimal;

public record CvAnalysisPreviewResponse(
        String cvId,
        String targetRole,
        BigDecimal score,
        BigDecimal estimatedImprovementPoints,
        Integer suggestedFixesCount,
        Integer assessedSkillsCount
) {
}