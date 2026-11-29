package org.welhire.b2c.interview.internal.ai.dto;

import java.util.List;

public record RoleSkillsResponse(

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