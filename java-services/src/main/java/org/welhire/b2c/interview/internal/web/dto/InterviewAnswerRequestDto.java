package org.welhire.b2c.interview.internal.web.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record InterviewAnswerRequestDto(

        @NotNull
        @Pattern(regexp = "[0-9a-f]{24}")
        String questionId,

        @Size(max = 20000)
        String answerText,

        @NotNull
        UUID answerToken

) {

        @Override
        public String toString() {

                return "InterviewAnswerRequestDto[" +
                        "questionId=" + questionId +
                        ", answerText=[REDACTED]" +
                        "]";
        }
}