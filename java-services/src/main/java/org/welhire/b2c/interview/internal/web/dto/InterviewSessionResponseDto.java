package org.welhire.b2c.interview.internal.web.dto;

import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;

import java.time.Instant;
import java.util.List;

public record InterviewSessionResponseDto(
        String interviewSessionId,
        String cvId,
        String jdId,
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