package org.welhire.b2c.interview.internal.ai.client;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.QuestionCategory;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.dto.InterviewAnalysisResponse;
import org.welhire.b2c.interview.internal.ai.dto.JdBasedInterviewAnalysisRequest;
import org.welhire.b2c.interview.internal.ai.dto.RoleBasedInterviewAnalysisRequest;
import org.welhire.b2c.interview.internal.ai.mock.MockInterviewAnalysisApi;
import org.welhire.b2c.interview.internal.document.InterviewAnswerDocument;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;
import org.welhire.b2c.interview.internal.repository.InterviewAnswerRepository;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MockInterviewAnalysisApiTest {

    private static final String SESSION_ID =
            new ObjectId().toHexString();

    private static final String CANDIDATE_ID =
            new ObjectId().toHexString();

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final String JD_ID =
            new ObjectId().toHexString();

    private static final String FIRST_QUESTION_ID =
            new ObjectId().toHexString();

    private static final String SECOND_QUESTION_ID =
            new ObjectId().toHexString();

    private static final String THIRD_QUESTION_ID =
            new ObjectId().toHexString();

    private static final URI ENDPOINT =
            URI.create(
                    "https://mock.invalid/ai/v1/interview/analysis"
            );

    @Mock
    private InterviewQuestionsRepository
            interviewQuestionsRepository;

    @Mock
    private InterviewAnswerRepository
            interviewAnswerRepository;

    private MockInterviewAnalysisApi mockInterviewAnalysisApi;

    @BeforeEach
    void setUp() {

        mockInterviewAnalysisApi =
                new MockInterviewAnalysisApi(

                        interviewQuestionsRepository,

                        interviewAnswerRepository
                );
    }

    @Test
    void shouldGenerateRoleBasedAnalysisUsingStoredQuestionIds() {

        stubCompletedInterview(
                InterviewType.ROLE_BASED
        );

        var response =
                mockInterviewAnalysisApi.analyzeRoleBased(

                        ENDPOINT,

                        createRoleRequest()
                );

        assertEquals(
                2,
                response.questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        assertEquals(
                FIRST_QUESTION_ID,
                response.questionByQuestionReview()
                        .questions()
                        .getFirst()
                        .questionId()
        );

        assertEquals(
                SECOND_QUESTION_ID,
                response.questionByQuestionReview()
                        .questions()
                        .getLast()
                        .questionId()
        );

        assertEquals(
                "Java",
                response.hardSkills()
                        .skills()
                        .getFirst()
                        .skill()
        );

        assertEquals(
                "Communication",
                response.softSkills()
                        .skills()
                        .getFirst()
                        .skill()
        );

        assertTrue(
                response.summary()
                        .verdict()
                        .contains("Mock evaluation")
        );
    }

    @Test
    void shouldGenerateJdBasedAnalysis() {

        stubCompletedInterview(
                InterviewType.JD_BASED
        );

        var response =
                mockInterviewAnalysisApi.analyzeJdBased(

                        ENDPOINT,

                        new JdBasedInterviewAnalysisRequest(

                                SESSION_ID,

                                CV_ID,

                                JD_ID
                        )
                );

        assertNotNull(
                response.interviewPerformance()
        );

        assertEquals(
                2,
                response.questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        assertEquals(
                FIRST_QUESTION_ID,
                response.questionByQuestionReview()
                        .questions()
                        .getFirst()
                        .questionId()
        );
    }

    @Test
    void shouldReturnOnlyMainQuestionReviews() {

        stubCompletedInterview(
                InterviewType.ROLE_BASED
        );

        var response =
                mockInterviewAnalysisApi.analyzeRoleBased(

                        ENDPOINT,

                        createRoleRequest()
                );

        var questionIds =
                response.questionByQuestionReview()
                        .questions()
                        .stream()
                        .map(InterviewAnalysisResponse.QuestionReview::questionId
                        )
                        .toList();

        assertEquals(
                List.of(
                        FIRST_QUESTION_ID,
                        SECOND_QUESTION_ID
                ),
                questionIds
        );

        /*
         * First main question contains two follow-ups.
         * Neither follow-up creates a separate evaluation entry.
         * The third generated main question was not asked.
         */
        assertEquals(
                2,
                response.questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        assertFalse(
                questionIds.contains(
                        THIRD_QUESTION_ID
                )
        );
    }

    @Test
    void shouldRejectMissingInterviewQuestions() {

        when(
                interviewQuestionsRepository.findById(
                        SESSION_ID
                )
        ).thenReturn(Optional.empty());

        assertAnalysisFailure();

        verifyNoInteractions(
                interviewAnswerRepository
        );
    }

    @Test
    void shouldRejectIncompleteQuestionExecution() {

        var document =
                createQuestionsDocument(
                        InterviewType.ROLE_BASED
                );

        document.setQuestionExecutionCompleted(false);

        document.setCurrentQuestionId(
                FIRST_QUESTION_ID
        );

        when(
                interviewQuestionsRepository.findById(
                        SESSION_ID
                )
        ).thenReturn(
                Optional.of(document)
        );

        assertAnalysisFailure();

        verifyNoInteractions(
                interviewAnswerRepository
        );
    }

    @Test
    void shouldRejectInterviewWithoutAnswers() {

        when(
                interviewQuestionsRepository.findById(
                        SESSION_ID
                )
        ).thenReturn(
                Optional.of(
                        createQuestionsDocument(
                                InterviewType.ROLE_BASED
                        )
                )
        );

        when(
                interviewAnswerRepository
                        .findByInterviewSessionIdAndCandidateIdOrderBySequenceNumberAsc(
                                SESSION_ID,
                                CANDIDATE_ID
                        )
        ).thenReturn(List.of());

        assertAnalysisFailure();
    }

    private void assertAnalysisFailure() {

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> mockInterviewAnalysisApi
                                .analyzeRoleBased(

                                        ENDPOINT,

                                        createRoleRequest()
                                )
                );

        assertEquals(
                InterviewSessionException.Code
                        .INTERVIEW_ANALYSIS_REQUEST_FAILED,
                exception.getCode()
        );
    }

    private void stubCompletedInterview(
            InterviewType interviewType
    ) {

        var document =
                createQuestionsDocument(interviewType);

        when(
                interviewQuestionsRepository.findById(
                        SESSION_ID
                )
        ).thenReturn(
                Optional.of(document)
        );

        var firstAnswer =
                createAnswer(
                        FIRST_QUESTION_ID,
                        1
                );

        firstAnswer.getFollowUps().add(
                createFollowUp(
                        "Can you elaborate?",
                        "This is my first follow-up answer."
                )
        );

        firstAnswer.getFollowUps().add(
                createFollowUp(
                        "Can you provide an example?",
                        "This is my second follow-up answer."
                )
        );

        var secondAnswer =
                createAnswer(
                        SECOND_QUESTION_ID,
                        2
                );

        when(
                interviewAnswerRepository
                        .findByInterviewSessionIdAndCandidateIdOrderBySequenceNumberAsc(
                                SESSION_ID,
                                CANDIDATE_ID
                        )
        ).thenReturn(
                List.of(
                        firstAnswer,
                        secondAnswer
                )
        );
    }

    private InterviewQuestionsDocument
    createQuestionsDocument(
            InterviewType interviewType
    ) {

        var document =
                new InterviewQuestionsDocument();

        document.setInterviewSessionId(SESSION_ID);

        document.setCandidateId(CANDIDATE_ID);

        document.setInterviewType(interviewType);

        document.setQuestionExecutionCompleted(true);

        document.setCurrentQuestionId(null);

        document.setVersion(0L);

        document.setCreatedAt(Instant.now());

        document.setQuestions(
                List.of(

                        createQuestion(

                                FIRST_QUESTION_ID,

                                1,

                                QuestionCategory.TECHNICAL_SKILL,

                                "Explain dependency injection.",

                                "Java"
                        ),

                        createQuestion(

                                SECOND_QUESTION_ID,

                                2,

                                QuestionCategory.SOFT_SKILL,

                                "Describe your communication approach.",

                                "Communication"
                        ),

                        createQuestion(

                                THIRD_QUESTION_ID,

                                3,

                                QuestionCategory.BEHAVIORAL_COMPETENCY,

                                "Describe an example of ownership.",

                                "Ownership"
                        )
                )
        );

        return document;
    }

    private InterviewQuestionsDocument.Question createQuestion(

            String questionId,

            int sequenceNumber,

            QuestionCategory category,

            String questionText,

            String skill
    ) {

        var question =
                new InterviewQuestionsDocument.Question();

        question.setQuestionId(questionId);

        question.setSequenceNumber(sequenceNumber);

        question.setCategory(category);

        question.setQuestion(questionText);

        question.setSkills(List.of(skill));

        question.setKeyCriterionChecklist(
                List.of(
                        "Conceptual understanding",
                        "Practical application"
                )
        );

        return question;
    }

    private InterviewAnswerDocument createAnswer(
            String questionId,
            int sequenceNumber
    ) {

        var answer =
                new InterviewAnswerDocument();

        answer.setQuestionId(questionId);

        answer.setInterviewSessionId(SESSION_ID);

        answer.setCandidateId(CANDIDATE_ID);

        answer.setSequenceNumber(sequenceNumber);

        answer.setAnswerText("Candidate main answer.");

        answer.setSubmittedAt(Instant.now());

        answer.setVersion(0L);

        return answer;
    }

    private InterviewAnswerDocument.FollowUp createFollowUp(

            String question,

            String answerText
    ) {

        var followUp =
                new InterviewAnswerDocument.FollowUp();

        followUp.setQuestion(question);

        followUp.setAnswerText(answerText);

        followUp.setGeneratedAt(
                Instant.now().minusSeconds(30)
        );

        followUp.setSubmittedAt(Instant.now());

        return followUp;
    }

    private RoleBasedInterviewAnalysisRequest
    createRoleRequest() {

        return new RoleBasedInterviewAnalysisRequest(

                SESSION_ID,

                CV_ID,

                "Java Developer",

                3,

                5
        );
    }
}