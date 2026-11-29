package org.welhire.b2c.interview.internal.ai.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record JdBasedInterviewAnalysisRequest(

        @NotNull
        UUID interviewSessionId,

        @NotNull
        UUID cvId,

        @NotNull
        UUID jdId

) {
}