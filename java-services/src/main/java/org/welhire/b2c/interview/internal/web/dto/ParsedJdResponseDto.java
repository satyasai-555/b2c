package org.welhire.b2c.interview.internal.web.dto;

import java.util.List;

public record ParsedJdResponseDto(

        String jdId,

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