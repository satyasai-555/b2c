package org.welhire.b2c.interview.internal.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record NextQuestionResponse(

        UUID questionId,

        UUID parentQuestionId,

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