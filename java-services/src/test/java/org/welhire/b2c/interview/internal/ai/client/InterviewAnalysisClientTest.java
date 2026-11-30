package org.welhire.b2c.interview.internal.ai.client;

import org.bson.types.ObjectId;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.dto.InterviewAnalysisResponse;
import org.welhire.b2c.interview.internal.ai.dto.JdBasedInterviewAnalysisRequest;
import org.welhire.b2c.interview.internal.ai.dto.RoleBasedInterviewAnalysisRequest;

import java.io.IOException;
import java.net.URI;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class InterviewAnalysisClientTest {

    private static final String SESSION_ID =
            new ObjectId().toHexString();

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final String JD_ID =
            new ObjectId().toHexString();

    private static final String FIRST_QUESTION_ID =
            new ObjectId().toHexString();

    private static final String SECOND_QUESTION_ID =
            new ObjectId().toHexString();

    private static final URI ENDPOINT =
            URI.create(
                    "https://mock.invalid/ai/v1/interview/analysis"
            );

    private static ValidatorFactory validatorFactory;

    private MockRestServiceServer mockServer;

    private InterviewAnalysisClient interviewAnalysisClient;

    @BeforeAll
    static void initializeValidator() {

        validatorFactory =
                Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeValidator() {

        validatorFactory.close();
    }

    @BeforeEach
    void setUp() {

        RestClient.Builder builder =
                RestClient.builder();

        mockServer =
                MockRestServiceServer
                        .bindTo(builder)
                        .build();

        RestClientAdapter adapter =
                RestClientAdapter.create(
                        builder.build()
                );

        InterviewAnalysisApi api =
                HttpServiceProxyFactory

                        .builderFor(adapter)

                        .build()

                        .createClient(
                                InterviewAnalysisApi.class
                        );

        interviewAnalysisClient =
                new InterviewAnalysisClient(

                        api,

                        ENDPOINT,

                        validatorFactory.getValidator()
                );
    }

    @AfterEach
    void verifyRequests() {

        mockServer.verify();
    }

    @Test
    void shouldAnalyzeRoleBasedInterview() {

        String expectedRequest = """
                {
                    "interviewSessionId": "%s",
                    "cvId": "%s",
                    "targetRole": "Java Developer",
                    "minExperience": 3,
                    "maxExperience": 5
                }
                """.formatted(
                SESSION_ID,
                CV_ID
        );

        mockServer.expect(requestTo(ENDPOINT))

                .andExpect(method(HttpMethod.POST))

                .andExpect(
                        content().contentTypeCompatibleWith(
                                MediaType.APPLICATION_JSON
                        )
                )

                .andExpect(
                        content().json(
                                expectedRequest,
                                JsonCompareMode.STRICT
                        )
                )

                .andRespond(
                        withSuccess(
                                validResponse(),
                                MediaType.APPLICATION_JSON
                        )
                );

        InterviewAnalysisResponse response =
                analyzeRoleBased();

        assertValidAnalysis(response);
    }

    @Test
    void shouldAnalyzeJdBasedInterview() {

        String expectedRequest = """
                {
                    "interviewSessionId": "%s",
                    "cvId": "%s",
                    "jdId": "%s"
                }
                """.formatted(
                SESSION_ID,
                CV_ID,
                JD_ID
        );

        mockServer.expect(requestTo(ENDPOINT))

                .andExpect(method(HttpMethod.POST))

                .andExpect(
                        content().contentTypeCompatibleWith(
                                MediaType.APPLICATION_JSON
                        )
                )

                .andExpect(
                        content().json(
                                expectedRequest,
                                JsonCompareMode.STRICT
                        )
                )

                .andRespond(
                        withSuccess(
                                validResponse(),
                                MediaType.APPLICATION_JSON
                        )
                );

        InterviewAnalysisResponse response =
                interviewAnalysisClient.analyzeJdBased(
                        createJdRequest()
                );

        assertValidAnalysis(response);
    }

    @Test
    void shouldAcceptOptionalQuestionReviewDetails() {

        stubResponse(validResponse());

        var response = analyzeRoleBased();

        var secondQuestion =
                response.questionByQuestionReview()
                        .questions()
                        .get(1);

        assertEquals(
                SECOND_QUESTION_ID,
                secondQuestion.questionId()
        );

        assertEquals(
                72,
                secondQuestion.score()
        );

        assertNull(
                secondQuestion.benchmarkIdealAnswer()
        );

        assertNull(
                secondQuestion.keyCriterionChecklistMapped()
        );

        assertNull(
                secondQuestion.commonMistake()
        );

        assertNull(
                secondQuestion.conceptsMissed()
        );
    }

    @Test
    void shouldAcceptEmptySkillLists() {

        String responseBody =
                validResponse().replace(
                        """
                        {"skill": "Java", "score": 95, "level": "Expert"}""",
                        ""
                );

        stubResponse(responseBody);

        var response = analyzeRoleBased();

        assertTrue(
                response.hardSkills().skills().isEmpty()
        );
    }

    @Test
    void shouldRejectInvalidExperienceRange() {

        var request =
                new RoleBasedInterviewAnalysisRequest(

                        SESSION_ID,

                        CV_ID,

                        "Java Developer",

                        10,

                        5
                );

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> interviewAnalysisClient
                                .analyzeRoleBased(request)
                );

        assertEquals(
                InterviewSessionException.Code.INVALID_REQUEST,
                exception.getCode()
        );
    }

    @Test
    void shouldRejectBlankTargetRole() {

        var request =
                new RoleBasedInterviewAnalysisRequest(

                        SESSION_ID,

                        CV_ID,

                        " ",

                        3,

                        5
                );

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> interviewAnalysisClient
                                .analyzeRoleBased(request)
                );

        assertEquals(
                InterviewSessionException.Code.INVALID_REQUEST,
                exception.getCode()
        );
    }

    @Test
    void shouldRejectJdRequestWithoutJdId() {

        var request =
                new JdBasedInterviewAnalysisRequest(

                        SESSION_ID,

                        CV_ID,

                        null
                );

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> interviewAnalysisClient
                                .analyzeJdBased(request)
                );

        assertEquals(
                InterviewSessionException.Code.INVALID_REQUEST,
                exception.getCode()
        );
    }

    @Test
    void shouldRejectNullRequest() {

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> interviewAnalysisClient
                                .analyzeRoleBased(null)
                );

        assertEquals(
                InterviewSessionException.Code.INVALID_REQUEST,
                exception.getCode()
        );
    }

    @Test
    void shouldRejectScoreGreaterThanOneHundred() {

        stubResponse(
                validResponse().replace(
                        "\"overallScore\": 65",
                        "\"overallScore\": 105"
                )
        );

        assertAnalysisFailure();
    }

    @Test
    void shouldRejectNegativeQuestionScore() {

        stubResponse(
                validResponse().replace(
                        "\"score\": 72",
                        "\"score\": -1"
                )
        );

        assertAnalysisFailure();
    }

    @Test
    void shouldRejectMissingRequiredScore() {

        stubResponse(
                validResponse().replace(
                        "\"overallScore\": 65,",
                        ""
                )
        );

        assertAnalysisFailure();
    }

    @Test
    void shouldRejectInvalidQuestionCount() {

        stubResponse(
                validResponse().replace(
                        "\"totalQuestionsAnalyzed\": 2",
                        "\"totalQuestionsAnalyzed\": 3"
                )
        );

        assertAnalysisFailure();
    }

    @Test
    void shouldRejectDuplicateQuestionIds() {

        stubResponse(
                validResponse().replace(
                        SECOND_QUESTION_ID.toString(),
                        FIRST_QUESTION_ID.toString()
                )
        );

        assertAnalysisFailure();
    }

    @Test
    void shouldRejectInvalidQuestionIdFormat() {

        stubResponse(
                validResponse().replace(
                        FIRST_QUESTION_ID.toString(),
                        "invalid-question-id"
                )
        );

        assertAnalysisFailure();
    }

    @Test
    void shouldRejectMissingResponseSections() {

        stubResponse("""
                {
                    "interviewPerformance": {
                        "overallScore": 65,
                        "performanceLevel": "Average"
                    }
                }
                """);

        assertAnalysisFailure();
    }

    @Test
    void shouldRejectEmptyResponse() {

        mockServer.expect(requestTo(ENDPOINT))

                .andRespond(
                        withNoContent()
                );

        assertAnalysisFailure();
    }

    @Test
    void shouldHandleAiHttpFailure() {

        mockServer.expect(requestTo(ENDPOINT))

                .andRespond(
                        withStatus(
                                HttpStatus.INTERNAL_SERVER_ERROR
                        ).body("Internal AI failure")
                );

        assertAnalysisFailure();
    }

    @Test
    void shouldHandleAiConnectionFailure() {

        mockServer.expect(requestTo(ENDPOINT))

                .andRespond(request -> {

                    throw new IOException(
                            "AI connection unavailable"
                    );
                });

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        this::analyzeRoleBased
                );

        assertEquals(
                InterviewSessionException.Code.SERVICE_UNAVAILABLE,
                exception.getCode()
        );

        assertNull(exception.getCause());
    }

    @Test
    void shouldRedactAnalysisResponseFromLogs() {

        stubResponse(validResponse());

        var response = analyzeRoleBased();

        assertEquals(
                "InterviewAnalysisResponse[REDACTED]",
                response.toString()
        );

        assertFalse(
                createRoleRequest()
                        .toString()
                        .contains("Java Developer")
        );
    }

    private void assertValidAnalysis(
            InterviewAnalysisResponse response
    ) {

        assertEquals(
                65,
                response.interviewPerformance()
                        .overallScore()
        );

        assertEquals(
                "Average",
                response.interviewPerformance()
                        .performanceLevel()
        );

        assertEquals(
                "Good foundational knowledge.",
                response.summary().verdict()
        );

        assertEquals(
                70,
                response.performanceAtAGlance()
                        .domainKnowledge()
                        .score()
        );

        assertEquals(
                90,
                response.hardSkills().totalScore()
        );

        assertEquals(
                "Java",
                response.hardSkills()
                        .skills()
                        .getFirst()
                        .skill()
        );

        assertEquals(
                95,
                response.hardSkills()
                        .skills()
                        .getFirst()
                        .score()
        );

        assertEquals(
                "Expert",
                response.hardSkills()
                        .skills()
                        .getFirst()
                        .level()
        );

        assertEquals(
                80,
                response.softSkills().totalScore()
        );

        assertEquals(
                85,
                response.behavioralSkills().totalScore()
        );

        assertEquals(
                1,
                response.whatsWorking().size()
        );

        assertEquals(
                1,
                response.whatToImprove().size()
        );

        assertEquals(
                2,
                response.questionByQuestionReview()
                        .totalQuestionsAnalyzed()
        );

        var firstQuestion =
                response.questionByQuestionReview()
                        .questions()
                        .getFirst();

        assertEquals(
                FIRST_QUESTION_ID,
                firstQuestion.questionId()
        );

        assertEquals(
                70,
                firstQuestion.score()
        );

        assertEquals(
                "Explain dependencies and inversion of control.",
                firstQuestion.benchmarkIdealAnswer()
        );

        assertEquals(
                2,
                firstQuestion.keyCriterionChecklistMapped()
                        .size()
        );

        assertEquals(
                1,
                firstQuestion.conceptsMissed().size()
        );
    }

    private void assertAnalysisFailure() {

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        this::analyzeRoleBased
                );

        assertEquals(
                InterviewSessionException.Code
                        .INTERVIEW_ANALYSIS_REQUEST_FAILED,
                exception.getCode()
        );

        assertNull(exception.getCause());
    }

    private InterviewAnalysisResponse analyzeRoleBased() {

        return interviewAnalysisClient.analyzeRoleBased(
                createRoleRequest()
        );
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

    private JdBasedInterviewAnalysisRequest createJdRequest() {

        return new JdBasedInterviewAnalysisRequest(

                SESSION_ID,

                CV_ID,

                JD_ID
        );
    }

    private void stubResponse(String body) {

        mockServer.expect(requestTo(ENDPOINT))

                .andExpect(method(HttpMethod.POST))

                .andRespond(
                        withSuccess(
                                body,
                                MediaType.APPLICATION_JSON
                        )
                );
    }

    private String validResponse() {

        return """
                {
                  "interviewPerformance": {
                    "overallScore": 65,
                    "performanceLevel": "Average"
                  },
                  "summary": {
                    "verdict": "Good foundational knowledge."
                  },
                  "performanceAtAGlance": {
                    "overallInterview": {
                      "score": 65
                    },
                    "domainKnowledge": {
                      "score": 70
                    }
                  },
                  "hardSkills": {
                    "totalScore": 90,
                    "skills": [
                      {"skill": "Java", "score": 95, "level": "Expert"}
                    ]
                  },
                  "softSkills": {
                    "totalScore": 80,
                    "skills": [
                      {
                        "skill": "Communication",
                        "score": 82,
                        "level": "Intermediate"
                      }
                    ]
                  },
                  "behavioralSkills": {
                    "totalScore": 85,
                    "skills": [
                      {
                        "skill": "Ownership",
                        "score": 85,
                        "level": "Advanced"
                      }
                    ]
                  },
                  "whatsWorking": [
                    {
                      "title": "Technical knowledge",
                      "description": "Understands foundational concepts."
                    }
                  ],
                  "whatToImprove": [
                    {
                      "title": "Practical examples",
                      "description": "Provide concrete implementation examples."
                    }
                  ],
                  "questionByQuestionReview": {
                    "totalQuestionsAnalyzed": 2,
                    "questions": [
                      {
                        "questionId": "%s",
                        "score": 70,
                        "benchmarkIdealAnswer":
                          "Explain dependencies and inversion of control.",
                        "keyCriterionChecklistMapped": [
                          "Understanding dependencies",
                          "Inversion of control"
                        ],
                        "commonMistake":
                          "Confusing dependency injection with object creation.",
                        "conceptsMissed": [
                          "Practical testability"
                        ]
                      },
                      {
                        "questionId": "%s",
                        "score": 72
                      }
                    ]
                  },
                  "usage": {
                    "embeddingTokens": 100,
                    "llmPromptTokens": 200,
                    "llmCompletionTokens": 300,
                    "totalLlmTokenCount": 500
                  }
                }
                """.formatted(

                FIRST_QUESTION_ID,

                SECOND_QUESTION_ID
        );
    }
}