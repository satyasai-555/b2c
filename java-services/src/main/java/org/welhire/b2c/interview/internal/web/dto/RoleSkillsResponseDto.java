package org.welhire.b2c.interview.internal.web.dto;

import java.util.List;

public record RoleSkillsResponseDto(

        List<String> suggestedSkills,

        List<String> alsoConsider,

        Usage usage

) {

    public record Usage(

            Long embeddingTokens,

            Long llmPromptTokens,

            Long llmCompletionTokens,

            Long totalLlmTokenCount

    ) {
    }
}