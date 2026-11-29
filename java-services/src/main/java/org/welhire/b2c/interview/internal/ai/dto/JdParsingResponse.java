package org.welhire.b2c.interview.internal.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record JdParsingResponse(

        String jobTitle,

        String jobDesignation,

        String department,

        String yearsOfExperience,

        List<String> hardSkills,

        List<String> softSkills,

        List<String> goodToHaveSkills,

        List<String> responsibilities,

        String educationQualification,

        List<String> behavioralCompetencies,

        String preferredQualifications,

        String workLocation,

        String contractType,

        String workMode,

        String workModeDesc,

        String companyName,

        String aboutCompany,

        String aboutBusiness,

        String industry,

        String seniorityLevel,

        String companySize,

        List<String> certifications,

        String benefitsAndPerks,

        String legalComplianceNotes,

        String jobSummary,

        List<String> suggestedSkills,

        List<String> alsoConsider,

        Usage usage

) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Usage(

            Long embeddingTokens,

            Long llmPromptTokens,

            Long llmCompletionTokens,

            Long totalLlmTokenCount

    ) {
    }
}