package org.welhire.b2c.interview.internal.mapper;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.welhire.b2c.interview.QuestionCategory;
import org.welhire.b2c.interview.internal.document.InterviewEvaluationDocument;
import org.welhire.b2c.interview.internal.model.InterviewEvaluationQuestionContext;
import org.welhire.b2c.interview.internal.web.dto.InterviewEvaluationResponseDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewQuestionReviewResponseDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewSessionResponseDto;

import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class InterviewEvaluationReportMapperTest {

    private static final String QUESTION_ID =
            new ObjectId().toHexString();

    private static final Instant EVALUATED_AT =
            Instant.parse("2026-11-28T10:30:00Z");

    private final InterviewEvaluationReportMapper mapper =
            Mappers.getMapper(
                    InterviewEvaluationReportMapper.class
            );

    @Test
    void shouldCombineMainQuestionAnswerAndEvaluation() {

        var response =
                mapper.toQuestionReview(

                        createQuestionContext(),

                        createQuestionReview()
                );

        assertEquals(
                QUESTION_ID,
                response.questionId()
        );

        assertEquals(
                QuestionCategory.TECHNICAL_SKILL,
                response.category()
        );

        assertEquals(
                List.of("Spring Boot"),
                response.skills()
        );

        assertEquals(
                "Explain dependency injection.",
                response.question()
        );

        assertEquals(
                "Dependency injection provides dependencies.",
                response.answerText()
        );

        assertEquals(
                70,
                response.score()
        );

        assertEquals(
                "Explain inversion of control.",
                response.benchmarkIdealAnswer()
        );

        assertEquals(
                List.of("Understanding dependencies"),
                response.keyCriterionChecklistMapped()
        );

        assertEquals(
                "Confusing creation with injection.",
                response.commonMistake()
        );

        assertEquals(
                List.of("Practical testability"),
                response.conceptsMissed()
        );
    }

    @Test
    void shouldPreserveOptionalQuestionReviewDetails() {

        var review =
                new InterviewEvaluationDocument.QuestionReview(

                        QUESTION_ID,

                        56,

                        null,

                        null,

                        null,

                        null
                );

        var response =
                mapper.toQuestionReview(

                        createQuestionContext(),

                        review
                );

        assertEquals(
                56,
                response.score()
        );

        assertNotNull(response.question());

        assertNotNull(response.answerText());

        assertNull(response.benchmarkIdealAnswer());

        assertNull(response.keyCriterionChecklistMapped());

        assertNull(response.commonMistake());

        assertNull(response.conceptsMissed());
    }

    @Test
    void shouldMapCompleteEvaluationReport() {

        var document = createEvaluationDocument();

        var questionResponse =
                mapper.toQuestionReview(

                        createQuestionContext(),

                        createQuestionReview()
                );

        var questionReview =
                new InterviewEvaluationResponseDto
                        .QuestionByQuestionReview(

                        1,

                        List.of(questionResponse)
                );

        var report =
                mapper.toReport(

                        document,

                        questionReview
                );

        assertEquals(
                EVALUATED_AT,
                report.evaluatedAt()
        );

        assertEquals(
                65,
                report.interviewPerformance()
                        .overallScore()
        );

        assertEquals(
                "Average",
                report.interviewPerformance()
                        .performanceLevel()
        );

        assertEquals(
                "Good foundational knowledge.",
                report.summary().verdict()
        );

        assertEquals(
                65,
                report.performanceAtAGlance()
                        .overallInterview()
                        .score()
        );

        assertEquals(
                70,
                report.performanceAtAGlance()
                        .domainKnowledge()
                        .score()
        );

        assertEquals(
                90,
                report.hardSkills().totalScore()
        );

        assertEquals(
                95,
                report.hardSkills()
                        .skills()
                        .getFirst()
                        .score()
        );

        assertEquals(
                "Expert",
                report.hardSkills()
                        .skills()
                        .getFirst()
                        .level()
        );

        assertEquals(
                80,
                report.softSkills().totalScore()
        );

        assertEquals(
                85,
                report.behavioralSkills().totalScore()
        );

        assertEquals(
                "Technical knowledge",
                report.whatsWorking()
                        .getFirst()
                        .title()
        );

        assertEquals(
                "Practical examples",
                report.whatToImprove()
                        .getFirst()
                        .title()
        );

        assertEquals(
                1,
                report.questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        assertEquals(
                QUESTION_ID,
                report.questionByQuestionReview()
                        .questions()
                        .getFirst()
                        .questionId()
        );
    }

    @Test
    void shouldNotExposeInternalFieldsInResponseDtos() {

        Set<String> questionFields =
                recordFields(
                        InterviewQuestionReviewResponseDto.class
                );

        Set<String> reportFields =
                recordFields(
                        InterviewEvaluationResponseDto.Report.class
                );

        Set<String> sessionFields =
                recordFields(
                        InterviewSessionResponseDto.class
                );

        assertFalse(
                questionFields.contains("followUps")
        );

        assertFalse(
                questionFields.contains("decisionAttemptId")
        );

        assertFalse(
                reportFields.contains("usage")
        );

        assertFalse(
                reportFields.contains("candidateId")
        );

        assertFalse(
                reportFields.contains("interviewEvaluationId")
        );

        assertFalse(
                sessionFields.contains("audioBlobUrl")
        );

        assertFalse(
                sessionFields.contains("videoBlobUrl")
        );

        assertFalse(
                sessionFields.contains("candidateId")
        );

        assertFalse(
                sessionFields.contains("interviewEvaluationId")
        );

        assertTrue(
                sessionFields.contains("interviewEvaluationStatus")
        );
    }

    @Test
    void shouldRedactQuestionAndEvaluationContentFromLogs() {

        var questionResponse =
                mapper.toQuestionReview(

                        createQuestionContext(),

                        createQuestionReview()
                );

        var report =
                mapper.toReport(

                        createEvaluationDocument(),

                        new InterviewEvaluationResponseDto
                                .QuestionByQuestionReview(

                                1,

                                List.of(questionResponse)
                        )
                );

        assertTrue(
                questionResponse.toString()
                        .contains("[REDACTED]")
        );

        assertFalse(
                questionResponse.toString()
                        .contains("Explain dependency injection.")
        );

        assertFalse(
                questionResponse.toString()
                        .contains("Dependency injection provides dependencies.")
        );

        assertFalse(
                questionResponse.toString()
                        .contains("Explain inversion of control.")
        );

        assertEquals(
                "Report[REDACTED]",
                report.toString()
        );
    }

    private Set<String> recordFields(Class<?> type) {

        return Arrays.stream(
                        type.getRecordComponents()
                )

                .map(RecordComponent::getName)

                .collect(Collectors.toSet());
    }

    private InterviewEvaluationQuestionContext
    createQuestionContext() {

        return new InterviewEvaluationQuestionContext(

                QUESTION_ID,

                1,

                QuestionCategory.TECHNICAL_SKILL,

                List.of("Spring Boot"),

                "Explain dependency injection.",

                "Dependency injection provides dependencies.",

                EVALUATED_AT.minusSeconds(120)
        );
    }

    private InterviewEvaluationDocument.QuestionReview
    createQuestionReview() {

        return new InterviewEvaluationDocument.QuestionReview(

                QUESTION_ID,

                70,

                "Explain inversion of control.",

                List.of("Understanding dependencies"),

                "Confusing creation with injection.",

                List.of("Practical testability")
        );
    }

    private InterviewEvaluationDocument
    createEvaluationDocument() {

        return new InterviewEvaluationDocument(

                new ObjectId().toHexString(),

                new ObjectId().toHexString(),

                new ObjectId().toHexString(),

                new InterviewEvaluationDocument
                        .InterviewPerformance(

                        65,

                        "Average"
                ),

                new InterviewEvaluationDocument
                        .Summary(
                        "Good foundational knowledge."
                ),

                new InterviewEvaluationDocument
                        .PerformanceAtAGlance(

                        new InterviewEvaluationDocument
                                .PerformanceScore(65),

                        new InterviewEvaluationDocument
                                .PerformanceScore(70)
                ),

                new InterviewEvaluationDocument
                        .SkillAnalysis(

                        90,

                        List.of(
                                new InterviewEvaluationDocument.Skill(

                                        "Java",

                                        95,

                                        "Expert"
                                )
                        )
                ),

                new InterviewEvaluationDocument
                        .SkillAnalysis(

                        80,

                        List.of()
                ),

                new InterviewEvaluationDocument
                        .SkillAnalysis(

                        85,

                        List.of()
                ),

                List.of(
                        new InterviewEvaluationDocument.Feedback(

                                "Technical knowledge",

                                "Understands foundational concepts."
                        )
                ),

                List.of(
                        new InterviewEvaluationDocument.Feedback(

                                "Practical examples",

                                "Provide implementation examples."
                        )
                ),

                new InterviewEvaluationDocument
                        .QuestionByQuestionReview(

                        1,

                        List.of(
                                createQuestionReview()
                        )
                ),

                EVALUATED_AT
        );
    }
}