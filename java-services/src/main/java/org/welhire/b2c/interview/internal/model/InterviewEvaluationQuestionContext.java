package org.welhire.b2c.interview.internal.model;

import org.welhire.b2c.interview.QuestionCategory;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InterviewEvaluationQuestionContext(

        UUID questionId,

        Integer sequenceNumber,

        QuestionCategory category,

        List<String> skills,

        String question,

        String answerText,

        Instant submittedAt

) {

    public InterviewEvaluationQuestionContext {

        skills = skills == null
                ? List.of()
                : List.copyOf(skills);
    }

    @Override
    public String toString() {

        return "InterviewEvaluationQuestionContext[" +
                "questionId=" + questionId +
                ", content=[REDACTED]" +
                "]";
    }
}