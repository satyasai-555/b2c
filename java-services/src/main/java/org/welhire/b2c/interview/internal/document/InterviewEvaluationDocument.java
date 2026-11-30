package org.welhire.b2c.interview.internal.document;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document(collection = "interview_evaluations")
public record InterviewEvaluationDocument(

        @Id
        String interviewEvaluationId,

        String interviewSessionId,

        String candidateId,

        InterviewPerformance interviewPerformance,

        Summary summary,

        PerformanceAtAGlance performanceAtAGlance,

        SkillAnalysis hardSkills,

        SkillAnalysis softSkills,

        SkillAnalysis behavioralSkills,

        List<Feedback> whatsWorking,

        List<Feedback> whatToImprove,

        QuestionByQuestionReview questionByQuestionReview,

        Instant createdAt

) {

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

            List<QuestionReview> questions

    ) {
    }

    public record QuestionReview(

            String questionId,

            Integer score,

            String benchmarkIdealAnswer,

            List<String> keyCriterionChecklistMapped,

            String commonMistake,

            List<String> conceptsMissed

    ) {
    }

    @Override
    public String toString() {

        return "InterviewEvaluationDocument[" +
                "evaluationId=" + interviewEvaluationId +
                ", interviewSessionId=" + interviewSessionId +
                ", candidateId=" + candidateId +
                ", evaluation=[REDACTED]" +
                "]";
    }
}