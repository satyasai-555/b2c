package org.welhire.b2c.interview.internal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;
import org.welhire.b2c.interview.internal.ai.dto.InterviewAnalysisResponse;
import org.welhire.b2c.interview.internal.document.InterviewEvaluationDocument;
import org.welhire.b2c.interview.internal.model.InterviewSession;

import java.time.Instant;

@Mapper(
        componentModel = MappingConstants.ComponentModel.SPRING,
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface InterviewEvaluationMapper {

    @Mapping(
            target = "interviewEvaluationId",
            source = "session.interviewEvaluationId"
    )
    @Mapping(
            target = "interviewSessionId",
            source = "session.interviewSessionId"
    )
    @Mapping(
            target = "candidateId",
            source = "session.candidateId"
    )
    @Mapping(
            target = "interviewPerformance",
            source = "response.interviewPerformance"
    )
    @Mapping(
            target = "summary",
            source = "response.summary"
    )
    @Mapping(
            target = "performanceAtAGlance",
            source = "response.performanceAtAGlance"
    )
    @Mapping(
            target = "hardSkills",
            source = "response.hardSkills"
    )
    @Mapping(
            target = "softSkills",
            source = "response.softSkills"
    )
    @Mapping(
            target = "behavioralSkills",
            source = "response.behavioralSkills"
    )
    @Mapping(
            target = "whatsWorking",
            source = "response.whatsWorking"
    )
    @Mapping(
            target = "whatToImprove",
            source = "response.whatToImprove"
    )
    @Mapping(
            target = "questionByQuestionReview",
            source = "response.questionByQuestionReview"
    )
    @Mapping(
            target = "createdAt",
            source = "createdAt"
    )
    InterviewEvaluationDocument toDocument(

            InterviewSession session,

            InterviewAnalysisResponse response,

            Instant createdAt
    );

    InterviewEvaluationDocument.InterviewPerformance
    toInterviewPerformance(
            InterviewAnalysisResponse.InterviewPerformance source
    );

    InterviewEvaluationDocument.Summary
    toSummary(
            InterviewAnalysisResponse.Summary source
    );

    InterviewEvaluationDocument.PerformanceAtAGlance
    toPerformanceAtAGlance(
            InterviewAnalysisResponse.PerformanceAtAGlance source
    );

    InterviewEvaluationDocument.PerformanceScore
    toPerformanceScore(
            InterviewAnalysisResponse.PerformanceScore source
    );

    InterviewEvaluationDocument.SkillAnalysis
    toSkillAnalysis(
            InterviewAnalysisResponse.SkillAnalysis source
    );

    InterviewEvaluationDocument.Skill
    toSkill(
            InterviewAnalysisResponse.Skill source
    );

    InterviewEvaluationDocument.Feedback
    toFeedback(
            InterviewAnalysisResponse.Feedback source
    );

    InterviewEvaluationDocument.QuestionByQuestionReview
    toQuestionByQuestionReview(
            InterviewAnalysisResponse.QuestionByQuestionReview source
    );

    InterviewEvaluationDocument.QuestionReview
    toQuestionReview(
            InterviewAnalysisResponse.QuestionReview source
    );
}