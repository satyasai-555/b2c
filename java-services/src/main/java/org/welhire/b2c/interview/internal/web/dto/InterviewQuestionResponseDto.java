package org.welhire.b2c.interview.internal.web.dto;

import org.welhire.b2c.interview.QuestionCategory;

import java.util.List;
import java.util.UUID;

public record InterviewQuestionResponseDto(
        String questionId,
        Integer sequenceNumber,
        QuestionCategory category,
        String question,
        List<String> skills,
        boolean followUp,
        UUID answerToken
) {
}