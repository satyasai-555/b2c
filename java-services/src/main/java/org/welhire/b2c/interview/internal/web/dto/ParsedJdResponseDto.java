package org.welhire.b2c.interview.internal.web.dto;

import java.util.List;
import java.util.UUID;

public record ParsedJdResponseDto(

        UUID jdId,

        String jobTitle,

        String companyName,

        String seniorityLevel,

        String yearsOfExperience,

        String workLocation,

        String workMode,

        List<String> suggestedSkills,

        List<String> alsoConsider

) {
}