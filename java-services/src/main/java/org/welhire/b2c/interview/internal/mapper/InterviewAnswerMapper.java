package org.welhire.b2c.interview.internal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;
import org.welhire.b2c.interview.internal.document.InterviewAnswerDocument;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;
import org.welhire.b2c.interview.internal.model.InterviewSession;

import java.time.Instant;

@Mapper(
        componentModel = MappingConstants.ComponentModel.SPRING,
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface InterviewAnswerMapper {

    @Mapping(
            target = "questionId",
            source = "question.questionId"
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
            target = "sequenceNumber",
            source = "question.sequenceNumber"
    )
    @Mapping(
            target = "answerText",
            source = "answerText"
    )
    @Mapping(
            target = "submittedAt",
            source = "submittedAt"
    )
    @Mapping(target = "followUps", ignore = true)
    @Mapping(target = "decisionAttemptId", ignore = true)
    @Mapping(target = "version", ignore = true)
    InterviewAnswerDocument toDocument(
            InterviewSession session,
            InterviewQuestionsDocument.Question question,
            String answerText,
            Instant submittedAt
    );
}