package org.welhire.b2c.interview.internal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;
import org.welhire.b2c.interview.internal.document.InterviewEvaluationDocument;
import org.welhire.b2c.interview.internal.model.InterviewEvaluationQuestionContext;
import org.welhire.b2c.interview.internal.web.dto.InterviewEvaluationResponseDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewQuestionReviewResponseDto;

@Mapper(
        componentModel = MappingConstants.ComponentModel.SPRING,
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface InterviewEvaluationReportMapper {

    @Mapping(
            target = "evaluatedAt",
            source = "document.createdAt"
    )
    @Mapping(
            target = "interviewPerformance",
            source = "document.interviewPerformance"
    )
    @Mapping(
            target = "summary",
            source = "document.summary"
    )
    @Mapping(
            target = "performanceAtAGlance",
            source = "document.performanceAtAGlance"
    )
    @Mapping(
            target = "hardSkills",
            source = "document.hardSkills"
    )
    @Mapping(
            target = "softSkills",
            source = "document.softSkills"
    )
    @Mapping(
            target = "behavioralSkills",
            source = "document.behavioralSkills"
    )
    @Mapping(
            target = "whatsWorking",
            source = "document.whatsWorking"
    )
    @Mapping(
            target = "whatToImprove",
            source = "document.whatToImprove"
    )
    @Mapping(
            target = "questionByQuestionReview",
            source = "questionByQuestionReview"
    )
    InterviewEvaluationResponseDto.Report toReport(

            InterviewEvaluationDocument document,

            InterviewEvaluationResponseDto.QuestionByQuestionReview
                    questionByQuestionReview
    );

    @Mapping(
            target = "questionId",
            source = "context.questionId"
    )
    @Mapping(
            target = "category",
            source = "context.category"
    )
    @Mapping(
            target = "skills",
            source = "context.skills"
    )
    @Mapping(
            target = "question",
            source = "context.question"
    )
    @Mapping(
            target = "answerText",
            source = "context.answerText"
    )
    @Mapping(
            target = "score",
            source = "review.score"
    )
    @Mapping(
            target = "benchmarkIdealAnswer",
            source = "review.benchmarkIdealAnswer"
    )
    @Mapping(
            target = "keyCriterionChecklistMapped",
            source = "review.keyCriterionChecklistMapped"
    )
    @Mapping(
            target = "commonMistake",
            source = "review.commonMistake"
    )
    @Mapping(
            target = "conceptsMissed",
            source = "review.conceptsMissed"
    )
    InterviewQuestionReviewResponseDto toQuestionReview(

            InterviewEvaluationQuestionContext context,

            InterviewEvaluationDocument.QuestionReview review
    );

    InterviewEvaluationResponseDto.InterviewPerformance
    toInterviewPerformance(
            InterviewEvaluationDocument.InterviewPerformance source
    );

    InterviewEvaluationResponseDto.Summary
    toSummary(
            InterviewEvaluationDocument.Summary source
    );

    InterviewEvaluationResponseDto.PerformanceAtAGlance
    toPerformanceAtAGlance(
            InterviewEvaluationDocument.PerformanceAtAGlance source
    );

    InterviewEvaluationResponseDto.PerformanceScore
    toPerformanceScore(
            InterviewEvaluationDocument.PerformanceScore source
    );

    InterviewEvaluationResponseDto.SkillAnalysis
    toSkillAnalysis(
            InterviewEvaluationDocument.SkillAnalysis source
    );

    InterviewEvaluationResponseDto.Skill
    toSkill(
            InterviewEvaluationDocument.Skill source
    );

    InterviewEvaluationResponseDto.Feedback
    toFeedback(
            InterviewEvaluationDocument.Feedback source
    );
}