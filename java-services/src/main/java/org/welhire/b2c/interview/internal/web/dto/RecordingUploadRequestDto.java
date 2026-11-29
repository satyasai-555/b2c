package org.welhire.b2c.interview.internal.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RecordingUploadRequestDto(
        @NotBlank
        @Size(max = 100)
        String contentType
) {
}