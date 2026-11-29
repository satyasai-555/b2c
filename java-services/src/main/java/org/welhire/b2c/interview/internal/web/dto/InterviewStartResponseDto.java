package org.welhire.b2c.interview.internal.web.dto;

public record InterviewStartResponseDto(

        InterviewSessionResponseDto session,

        InterviewQuestionResponseDto firstQuestion

) {
}