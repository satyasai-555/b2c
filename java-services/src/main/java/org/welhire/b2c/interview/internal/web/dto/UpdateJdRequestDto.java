package org.welhire.b2c.interview.internal.web.dto;

import jakarta.validation.constraints.Size;

public record UpdateJdRequestDto(

        @Size(max = 200)
        String jobTitle,

        @Size(max = 200)
        String companyName,

        @Size(max = 100)
        String seniorityLevel,

        @Size(max = 100)
        String yearsOfExperience,

        @Size(max = 200)
        String workLocation,

        @Size(max = 100)
        String workMode

) {
}