package org.welhire.b2c.interview.internal.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;


@JsonIgnoreProperties(ignoreUnknown = true)
public record NextQuestionResponse(

        String questionId,

        String parentQuestionId,

        Boolean followUp,

        String question

) {

    @Override
    public String toString() {

        return "NextQuestionResponse[" +
                "questionId=" + questionId +
                ", parentQuestionId=" + parentQuestionId +
                ", followUp=" + followUp +
                ", question=[REDACTED]" +
                "]";
    }
}