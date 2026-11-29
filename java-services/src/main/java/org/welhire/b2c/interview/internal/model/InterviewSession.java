package org.welhire.b2c.interview.internal.model;

import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InterviewSession(

        UUID interviewSessionId,

        UUID candidateId,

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

        String audioBlobUrl,

        String videoBlobUrl,

        Instant audioUpdatedAt,

        Instant videoUpdatedAt,

        UUID interviewEvaluationId,

        InterviewEvaluationStatus interviewEvaluationStatus,

        Instant interviewEvaluationUpdatedAt

) {

    public InterviewSession {

        selectedSkills =
                selectedSkills == null
                        ? List.of()
                        : List.copyOf(selectedSkills);
    }
}