package org.welhire.b2c.interview.internal.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record RecordingCompleteRequestDto(

        @Positive
        long sizeBytes,

        @NotBlank
        @Size(max = 200)
        String etag

) {
}