package org.welhire.b2c.interview.internal.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JdParsingRequest(

        @NotBlank(message = "Job description text is required")
        @Size(
                max = 20000,
                message = "Job description text must not exceed 20000 characters"
        )
        String jobDescriptionText

) {
}