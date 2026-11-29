package org.welhire.b2c.interview.internal.ai.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record RoleBasedInterviewAnalysisRequest(

        @NotNull
        UUID interviewSessionId,

        @NotNull
        UUID cvId,

        @NotBlank
        @Size(max = 200)
        String targetRole,

        @NotNull
        @Min(0)
        Integer minExperience,

        @NotNull
        @Min(0)
        Integer maxExperience

) {

    @Override
    public String toString() {

        return "RoleBasedInterviewAnalysisRequest[" +
                "interviewSessionId=" + interviewSessionId +
                ", cvId=" + cvId +
                ", context=[REDACTED]" +
                "]";
    }
}