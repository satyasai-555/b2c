package org.welhire.b2c.interview.internal.mapper;

import org.bson.types.ObjectId;
import org.mapstruct.*;
import org.welhire.b2c.interview.QuestionCategory;
import org.welhire.b2c.interview.internal.ai.dto.QuestionGenerationResponse;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;
import org.welhire.b2c.interview.internal.model.AnswerSubmissionToken;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.web.dto.InterviewQuestionResponseDto;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Mapper(
        componentModel = MappingConstants.ComponentModel.SPRING,
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface InterviewQuestionsMapper {

    @Mapping(target = "questionId", source = "questionId")
    @Mapping(target = "sequenceNumber", source = "sequenceNumber")
    @Mapping(target = "category", source = "category")
    @Mapping(target = "question", source = "source.question")
    @Mapping(target = "skills", source = "source.skills")
    @Mapping(
            target = "keyCriterionChecklist",
            source = "source.keyCriterionChecklist"
    )
    InterviewQuestionsDocument.Question toQuestion(
            QuestionGenerationResponse.Question source,
            String questionId,
            int sequenceNumber,
            QuestionCategory category
    );

    @Mapping(
            target = "interviewSessionId",
            source = "session.interviewSessionId"
    )
    @Mapping(
            target = "candidateId",
            source = "session.candidateId"
    )
    @Mapping(
            target = "interviewType",
            source = "session.interviewType"
    )
    @Mapping(
            target = "questions",
            source = "questions"
    )
    @Mapping(
            target = "createdAt",
            source = "createdAt"
    )
    @Mapping(target = "currentQuestionId", ignore = true)
    @Mapping(target = "questionExecutionCompleted", ignore = true)
    @Mapping(target = "version", ignore = true)
    InterviewQuestionsDocument toDocument(
            InterviewSession session,
            List<InterviewQuestionsDocument.Question> questions,
            Instant createdAt
    );

    default InterviewQuestionsDocument toDocument(
            InterviewSession session,
            QuestionGenerationResponse response,
            Instant createdAt
    ) {

        List<InterviewQuestionsDocument.Question> questions =
                new ArrayList<>();

        appendQuestions(
                questions,
                response.technicalSkillQuestions(),
                QuestionCategory.TECHNICAL_SKILL
        );

        appendQuestions(
                questions,
                response.softSkillQuestions(),
                QuestionCategory.SOFT_SKILL
        );

        appendQuestions(
                questions,
                response.behavioralCompetencyQuestions(),
                QuestionCategory.BEHAVIORAL_COMPETENCY
        );

        return toDocument(
                session,
                List.copyOf(questions),
                createdAt
        );
    }

    @AfterMapping
    default void initializeQuestionExecution(

            @MappingTarget
            InterviewQuestionsDocument document
    ) {

        if (document.getQuestions() == null
                || document.getQuestions().isEmpty()) {

            throw new IllegalStateException(
                    "Generated interview questions are unavailable"
            );
        }

        document.setCurrentQuestionId(
                document.getQuestions()
                        .getFirst()
                        .getQuestionId()
        );

        document.setQuestionExecutionCompleted(false);
    }

    default InterviewQuestionResponseDto toResponseDto(
            InterviewQuestionsDocument.Question question
    ) {

        if (question == null) {

            return null;
        }

        return new InterviewQuestionResponseDto(
                question.getQuestionId(),
                question.getSequenceNumber(),
                question.getCategory(),
                question.getQuestion(),
                question.getSkills(),
                false,
                AnswerSubmissionToken.mainQuestion(
                        question.getQuestionId()
                )
        );
    }

    private void appendQuestions(
            List<InterviewQuestionsDocument.Question> target,
            List<QuestionGenerationResponse.Question> source,
            QuestionCategory category
    ) {

        for (QuestionGenerationResponse.Question question : source) {

            target.add(
                    toQuestion(
                            question,
                            new ObjectId().toHexString(),
                            target.size() + 1,
                            category
                    )
            );
        }
    }
}