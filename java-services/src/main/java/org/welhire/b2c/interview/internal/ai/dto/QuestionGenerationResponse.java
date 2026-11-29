package org.welhire.b2c.interview.internal.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record QuestionGenerationResponse(

        List<Question> technicalSkillQuestions,

        List<Question> softSkillQuestions,

        List<Question> behavioralCompetencyQuestions,

        Usage usage

) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Question(

            String question,

            List<String> skills,

            List<String> keyCriterionChecklist

    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Usage(

            Long embeddingTokens,

            Long llmPromptTokens,

            Long llmCompletionTokens,

            Long totalLlmTokenCount

    ) {
    }
}