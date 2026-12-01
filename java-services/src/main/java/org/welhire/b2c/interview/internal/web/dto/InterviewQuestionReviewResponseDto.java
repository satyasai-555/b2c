package org.welhire.b2c.interview.internal.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.welhire.b2c.interview.QuestionCategory;

import java.util.List;

public record InterviewQuestionReviewResponseDto(

        String questionId,

        QuestionCategory category,

        List<String> skills,

        String question,

        @JsonInclude(JsonInclude.Include.ALWAYS)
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