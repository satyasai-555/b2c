package org.welhire.b2c.interview.internal.mapper;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.internal.ai.dto.InterviewAnalysisResponse;
import org.welhire.b2c.interview.internal.document.InterviewEvaluationDocument;
import org.welhire.b2c.interview.internal.model.InterviewSession;

import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class InterviewEvaluationMapperTest {

    private static final String EVALUATION_ID =
            new ObjectId().toHexString();

    private static final String SESSION_ID =
            new ObjectId().toHexString();

    private static final String CANDIDATE_ID =
            new ObjectId().toHexString();

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final String FIRST_QUESTION_ID =
            new ObjectId().toHexString();

    private static final String SECOND_QUESTION_ID =
            new ObjectId().toHexString();

    private static final Instant CREATED_AT =
            Instant.parse("2026-11-28T10:00:00Z");

    private static final String VERDICT =
            "Good foundational knowledge.";

    private final InterviewEvaluationMapper mapper =
            Mappers.getMapper(
                    InterviewEvaluationMapper.class
            );

    @Test
    void shouldMapEvaluationIdentifiersAndMetadata() {

        var document =
                mapper.toDocument(

                        createSession(),

                        createAnalysisResponse(),

                        CREATED_AT
                );

        assertEquals(
                EVALUATION_ID,
                document.interviewEvaluationId()
        );

        assertEquals(
                SESSION_ID,
                document.interviewSessionId()
        );

        assertEquals(
                CANDIDATE_ID,
                document.candidateId()
        );

        assertEquals(
                CREATED_AT,
                document.createdAt()
        );
    }

    @Test
    void shouldMapInterviewPerformanceAndSummary() {

        var document = createDocument();

        assertEquals(
                65,
                document.interviewPerformance()
                        .overallScore()
        );

        assertEquals(
                "Average",
                document.interviewPerformance()
                        .performanceLevel()
        );

        assertEquals(
                VERDICT,
                document.summary().verdict()
        );

        assertEquals(
                65,
                document.performanceAtAGlance()
                        .overallInterview()
                        .score()
        );

        assertEquals(
                70,
                document.performanceAtAGlance()
                        .domainKnowledge()
                        .score()
        );
    }

    @Test
    void shouldPreserveAiSkillScoresWithoutRecalculation() {

        var document = createDocument();

        assertEquals(
                90,
                document.hardSkills().totalScore()
        );

        assertEquals(
                80,
                document.softSkills().totalScore()
        );

        assertEquals(
                85,
                document.behavioralSkills().totalScore()
        );

        var hardSkill =
                document.hardSkills()
                        .skills()
                        .getFirst();

        assertEquals(
                "Java",
                hardSkill.skill()
        );

        assertEquals(
                95,
                hardSkill.score()
        );

        assertEquals(
                "Expert",
                hardSkill.level()
        );

        assertEquals(
                "Communication",
                document.softSkills()
                        .skills()
                        .getFirst()
                        .skill()
        );

        assertEquals(
                "Ownership",
                document.behavioralSkills()
                        .skills()
                        .getFirst()
                        .skill()
        );
    }

    @Test
    void shouldMapStrengthsAndImprovements() {

        var document = createDocument();

        assertEquals(
                1,
                document.whatsWorking().size()
        );

        assertEquals(
                "Technical understanding",
                document.whatsWorking()
                        .getFirst()
                        .title()
        );

        assertEquals(
                "Understands core concepts.",
                document.whatsWorking()
                        .getFirst()
                        .description()
        );

        assertEquals(
                1,
                document.whatToImprove().size()
        );

        assertEquals(
                "Practical examples",
                document.whatToImprove()
                        .getFirst()
                        .title()
        );

        assertEquals(
                "Provide implementation examples.",
                document.whatToImprove()
                        .getFirst()
                        .description()
        );
    }

    @Test
    void shouldMapCompleteMainQuestionReview() {

        var document = createDocument();

        assertEquals(
                2,
                document.questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        var review =
                document.questionByQuestionReview()
                        .questions()
                        .getFirst();

        assertEquals(
                FIRST_QUESTION_ID,
                review.questionId()
        );

        assertEquals(
                70,
                review.score()
        );

        assertEquals(
                "Explain dependency injection clearly.",
                review.benchmarkIdealAnswer()
        );

        assertEquals(
                List.of(
                        "Understanding dependencies",
                        "Inversion of control"
                ),
                review.keyCriterionChecklistMapped()
        );

        assertEquals(
                "Confusing dependency creation with injection.",
                review.commonMistake()
        );

        assertEquals(
                List.of(
                        "Practical testability"
                ),
                review.conceptsMissed()
        );
    }

    @Test
    void shouldPreserveOptionalQuestionReviewDetails() {

        var document = createDocument();

        var review =
                document.questionByQuestionReview()
                        .questions()
                        .getLast();

        assertEquals(
                SECOND_QUESTION_ID,
                review.questionId()
        );

        assertEquals(
                72,
                review.score()
        );

        assertNull(
                review.benchmarkIdealAnswer()
        );

        assertNull(
                review.keyCriterionChecklistMapped()
        );

        assertNull(
                review.commonMistake()
        );

        assertNull(
                review.conceptsMissed()
        );
    }

    @Test
    void shouldNotIncludeUsageOrRecordingReferences() {

        var componentNames =
                Arrays.stream(
                                InterviewEvaluationDocument.class
                                        .getRecordComponents()
                        )
                        .map(RecordComponent::getName)
                        .collect(Collectors.toSet());

        assertFalse(componentNames.contains("usage"));

        assertFalse(componentNames.contains("audioBlobUrl"));

        assertFalse(componentNames.contains("videoBlobUrl"));

        assertFalse(componentNames.contains("followUps"));

        assertFalse(componentNames.contains("interviewEvaluationStatus"));
    }

    @Test
    void shouldRedactEvaluationContentFromLogs() {

        var document = createDocument();

        String value = document.toString();

        assertTrue(
                value.contains(
                        EVALUATION_ID.toString()
                )
        );

        assertTrue(
                value.contains("[REDACTED]")
        );

        assertFalse(
                value.contains(VERDICT)
        );

        assertFalse(
                value.contains(
                        "Explain dependency injection clearly."
                )
        );
    }

    private InterviewEvaluationDocument createDocument() {

        return mapper.toDocument(

                createSession(),

                createAnalysisResponse(),

                CREATED_AT
        );
    }

    private InterviewSession createSession() {

        return new InterviewSession(

                SESSION_ID,

                CANDIDATE_ID,

                CV_ID,

                null,

                InterviewType.ROLE_BASED,

                "Java Developer",

                3,

                5,

                List.of("Java", "Spring Boot"),

                InterviewStatus.COMPLETED,

                2,

                CREATED_AT.minusSeconds(1200),

                CREATED_AT,

                CREATED_AT.minusSeconds(1000),

                CREATED_AT.minusSeconds(30),

                null,

                null,

                null,

                null,

                null,

                EVALUATION_ID,

                InterviewEvaluationStatus.PROCESSING,

                CREATED_AT
        );
    }

    private InterviewAnalysisResponse createAnalysisResponse() {

        return new InterviewAnalysisResponse(

                new InterviewAnalysisResponse
                        .InterviewPerformance(

                        65,

                        "Average"
                ),

                new InterviewAnalysisResponse
                        .Summary(VERDICT),

                new InterviewAnalysisResponse
                        .PerformanceAtAGlance(

                        new InterviewAnalysisResponse
                                .PerformanceScore(65),

                        new InterviewAnalysisResponse
                                .PerformanceScore(70)
                ),

                new InterviewAnalysisResponse
                        .SkillAnalysis(

                        90,

                        List.of(
                                new InterviewAnalysisResponse.Skill(

                                        "Java",

                                        95,

                                        "Expert"
                                )
                        )
                ),

                new InterviewAnalysisResponse
                        .SkillAnalysis(

                        80,

                        List.of(
                                new InterviewAnalysisResponse.Skill(

                                        "Communication",

                                        82,

                                        "Intermediate"
                                )
                        )
                ),

                new InterviewAnalysisResponse
                        .SkillAnalysis(

                        85,

                        List.of(
                                new InterviewAnalysisResponse.Skill(

                                        "Ownership",

                                        85,

                                        "Advanced"
                                )
                        )
                ),

                List.of(
                        new InterviewAnalysisResponse.Feedback(

                                "Technical understanding",

                                "Understands core concepts."
                        )
                ),

                List.of(
                        new InterviewAnalysisResponse.Feedback(

                                "Practical examples",

                                "Provide implementation examples."
                        )
                ),

                new InterviewAnalysisResponse
                        .QuestionByQuestionReview(

                        2,

                        List.of(

                                new InterviewAnalysisResponse
                                        .QuestionReview(

                                        FIRST_QUESTION_ID,

                                        70,

                                        "Explain dependency injection clearly.",

                                        List.of(
                                                "Understanding dependencies",
                                                "Inversion of control"
                                        ),

                                        "Confusing dependency creation with injection.",

                                        List.of(
                                                "Practical testability"
                                        )
                                ),

                                new InterviewAnalysisResponse
                                        .QuestionReview(

                                        SECOND_QUESTION_ID,

                                        72,

                                        null,

                                        null,

                                        null,

                                        null
                                )
                        )
                )
        );
    }
}