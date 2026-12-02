package org.welhire.b2c.shared.candidate;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CandidateResponse(
        boolean success,
        CandidateData data
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CandidateData(
            Candidate candidate
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Candidate(
            String id,
            String currentCvId,
            String targetRole,
            Integer minExperience,
            Integer maxExperience
    ) {
    }
}