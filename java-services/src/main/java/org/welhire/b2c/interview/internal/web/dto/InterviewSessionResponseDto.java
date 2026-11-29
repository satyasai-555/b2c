package org.welhire.b2c.interview.internal.web.dto;

import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InterviewSessionResponseDto(
        UUID interviewSessionId,
        UUID cvId,
        UUID jdId,
        InterviewType interviewType,
        String targetRole,
        Integer minExperience,
        Integer maxExperience,
        List<String> selectedSkills,
        InterviewStatus status,
        Integer totalQuestions,
        Instant createdAt,
        Instant updatedAt,
        Instant startedAt,
        Instant completedAt,
        Instant terminatedAt,
        InterviewEvaluationStatus interviewEvaluationStatus
) {
}