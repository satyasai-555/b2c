package org.welhire.b2c.interview.internal.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;

@JsonIgnoreProperties(
        value = {"usage"},
        ignoreUnknown = true
)
public record InterviewAnalysisResponse(

        @NotNull
        @Valid
        InterviewPerformance interviewPerformance,

        @NotNull
        @Valid
        Summary summary,

        @NotNull
        @Valid
        PerformanceAtAGlance performanceAtAGlance,

        @NotNull
        @Valid
        SkillAnalysis hardSkills,

        @NotNull
        @Valid
        SkillAnalysis softSkills,

        @NotNull
        @Valid
        SkillAnalysis behavioralSkills,

        @NotNull
        @Valid
        List<@NotNull Feedback> whatsWorking,

        @NotNull
        @Valid
        List<@NotNull Feedback> whatToImprove,

        @NotNull
        @Valid
        QuestionByQuestionReview questionByQuestionReview

) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record InterviewPerformance(

            @NotNull
            @Min(0)
            @Max(100)
            Integer overallScore,

            @NotBlank
            String performanceLevel

    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Summary(

            @NotBlank
            String verdict

    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PerformanceAtAGlance(

            @NotNull
            @Valid
            PerformanceScore overallInterview,

            @NotNull
            @Valid
            PerformanceScore domainKnowledge

    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PerformanceScore(

            @NotNull
            @Min(0)
            @Max(100)
            Integer score

    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SkillAnalysis(

            @NotNull
            @Min(0)
            @Max(100)
            Integer totalScore,

            @NotNull
            @Valid
            List<@NotNull Skill> skills

    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Skill(

            @NotBlank
            String skill,

            @NotNull
            @Min(0)
            @Max(100)
            Integer score,

            @NotBlank
            String level

    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Feedback(

            @NotBlank
            String title,

            @NotBlank
            String description

    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record QuestionByQuestionReview(

            @NotNull
            @Min(0)
            Integer totalQuestionsAnalyzed,

            @NotNull
            @Valid
            List<@NotNull QuestionReview> questions

    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record QuestionReview(

            @NotNull
            @Pattern(regexp = "[0-9a-f]{24}")
            String questionId,

            @NotNull
            @Min(0)
            @Max(100)
            Integer score,

            String benchmarkIdealAnswer,

            List<@NotBlank String> keyCriterionChecklistMapped,

            String commonMistake,

            List<@NotBlank String> conceptsMissed

    ) {
    }

    @Override
    public String toString() {

        return "InterviewAnalysisResponse[REDACTED]";
    }
}