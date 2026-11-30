package org.welhire.b2c.interview.internal.web.dto;

import org.welhire.b2c.interview.InterviewStatus;


public record InterviewProgressResponseDto(

        String interviewSessionId,

        InterviewStatus status,

        Integer totalQuestions,

        Integer answeredQuestions,

        boolean allQuestionsAnswered,

        InterviewQuestionResponseDto currentQuestion,

        boolean nextQuestionDecisionPending

) {
}