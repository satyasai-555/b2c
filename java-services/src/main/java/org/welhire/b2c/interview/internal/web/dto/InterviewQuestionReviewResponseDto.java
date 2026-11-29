package org.welhire.b2c.interview.internal.web.dto;

import org.welhire.b2c.interview.QuestionCategory;

import java.util.List;
import java.util.UUID;

public record InterviewQuestionReviewResponseDto(

        UUID questionId,

        QuestionCategory category,

        List<String> skills,

        String question,

        String answerText,

        Integer score,

        String benchmarkIdealAnswer,

        List<String> keyCriterionChecklistMapped,

        String commonMistake,

        List<String> conceptsMissed

) {

    @Override
    public String toString() {

        return "InterviewQuestionReviewResponseDto[" +
                "questionId=" + questionId +
                ", content=[REDACTED]" +
                "]";
    }
}