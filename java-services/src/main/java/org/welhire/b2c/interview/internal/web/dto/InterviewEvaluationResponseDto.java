package org.welhire.b2c.interview.internal.web.dto;

import java.time.Instant;
import java.util.List;

public record InterviewEvaluationResponseDto(

        InterviewSessionResponseDto session,

        Report report

) {

    public record Report(

            Instant evaluatedAt,

            InterviewPerformance interviewPerformance,

            Summary summary,

            PerformanceAtAGlance performanceAtAGlance,

            SkillAnalysis hardSkills,

            SkillAnalysis softSkills,

            SkillAnalysis behavioralSkills,

            List<Feedback> whatsWorking,

            List<Feedback> whatToImprove,

            QuestionByQuestionReview questionByQuestionReview

    ) {

        @Override
        public String toString() {

            return "Report[REDACTED]";
        }
    }

    public record InterviewPerformance(

            Integer overallScore,

            String performanceLevel

    ) {
    }

    public record Summary(

            String verdict

    ) {
    }

    public record PerformanceAtAGlance(

            PerformanceScore overallInterview,

            PerformanceScore domainKnowledge

    ) {
    }

    public record PerformanceScore(

            Integer score

    ) {
    }

    public record SkillAnalysis(

            Integer totalScore,

            List<Skill> skills

    ) {
    }

    public record Skill(

            String skill,

            Integer score,

            String level

    ) {
    }

    public record Feedback(

            String title,

            String description

    ) {
    }

    public record QuestionByQuestionReview(

            Integer totalQuestionsAnalyzed,

            List<InterviewQuestionReviewResponseDto> questions

    ) {
    }

    @Override
    public String toString() {

        return "InterviewEvaluationResponseDto[" +
                "interviewSessionId=" +
                (session == null
                        ? null
                        : session.interviewSessionId()) +
                ", interviewEvaluationStatus=" +
                (session == null
                        ? null
                        : session.interviewEvaluationStatus()) +
                ", report=[REDACTED]" +
                "]";
    }
}