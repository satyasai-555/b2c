package org.welhire.b2c.interview.internal.ai.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;


public record JdBasedInterviewAnalysisRequest(

        @NotNull
        @Pattern(regexp = "[0-9a-f]{24}")
        String interviewSessionId,

        @NotNull
        @Pattern(regexp = "[0-9a-f]{24}")
        String cvId,

        @NotNull
        @Pattern(regexp = "[0-9a-f]{24}")
        String jdId

) {
}