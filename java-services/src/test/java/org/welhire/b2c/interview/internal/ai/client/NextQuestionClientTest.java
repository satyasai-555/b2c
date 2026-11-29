package org.welhire.b2c.interview.internal.ai.client;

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
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionRequest;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionResponse;

import java.io.IOException;
import java.net.URI;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class NextQuestionClientTest {

    private static final UUID INTERVIEW_SESSION_ID =
            UUID.randomUUID();

    private static final UUID CURRENT_QUESTION_ID =
            UUID.randomUUID();

    private static final UUID NEXT_QUESTION_ID =
            UUID.randomUUID();

    private static final String ANSWER =
            "Dependency injection provides object dependencies.";

    private static final String FOLLOW_UP_QUESTION =
            "How does constructor injection improve testability?";

    private static final String NEXT_QUESTION =
            "Explain Spring Boot auto-configuration.";

    private static final URI ENDPOINT =
            URI.create(
                    "https://mock.invalid/next-question/"
            );

    private static ValidatorFactory validatorFactory;

    private MockRestServiceServer mockServer;

    private NextQuestionClient nextQuestionClient;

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

        NextQuestionApi api =
                HttpServiceProxyFactory
                        .builderFor(adapter)
                        .build()
                        .createClient(
                                NextQuestionApi.class
                        );

        nextQuestionClient =
                new NextQuestionClient(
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
    void shouldReturnFollowUpQuestion() {

        String expectedRequest = """
                {
                    "interviewSessionId": "%s",
                    "questionId": "%s",
                    "answer": "%s"
                }
                """.formatted(
                INTERVIEW_SESSION_ID,
                CURRENT_QUESTION_ID,
                ANSWER
        );

        String responseBody = """
                {
                    "parentQuestionId": "%s",
                    "followUp": true,
                    "question": "%s"
                }
                """.formatted(
                CURRENT_QUESTION_ID,
                FOLLOW_UP_QUESTION
        );

        mockServer.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(
                        content().contentTypeCompatibleWith(
                                MediaType.APPLICATION_JSON
                        )
                )
                .andExpect(content().json(expectedRequest))
                .andRespond(
                        withSuccess(
                                responseBody,
                                MediaType.APPLICATION_JSON
                        )
                );

        NextQuestionResponse response =
                getNextQuestion();

        assertTrue(response.followUp());

        assertEquals(
                CURRENT_QUESTION_ID,
                response.parentQuestionId()
        );

        assertEquals(
                FOLLOW_UP_QUESTION,
                response.question()
        );

        assertNull(response.questionId());

        assertFalse(
                response.toString()
                        .contains(FOLLOW_UP_QUESTION)
        );

        assertFalse(
                createRequest().toString()
                        .contains(ANSWER)
        );
    }

    @Test
    void shouldReturnNextMainQuestion() {

        stubResponse("""
                {
                    "questionId": "%s",
                    "followUp": false,
                    "question": "%s"
                }
                """.formatted(
                NEXT_QUESTION_ID,
                NEXT_QUESTION
        ));

        NextQuestionResponse response =
                getNextQuestion();

        assertFalse(response.followUp());

        assertEquals(
                NEXT_QUESTION_ID,
                response.questionId()
        );

        assertEquals(
                NEXT_QUESTION,
                response.question()
        );

        assertNull(response.parentQuestionId());
    }

    @Test
    void shouldReturnEndOfQuestionsResponse() {

        stubResponse("""
                {
                    "questionId": null,
                    "followUp": false,
                    "question": null
                }
                """);

        NextQuestionResponse response =
                getNextQuestion();

        assertFalse(response.followUp());

        assertNull(response.questionId());

        assertNull(response.parentQuestionId());

        assertNull(response.question());
    }

    @Test
    void shouldRejectMissingFollowUpFlag() {

        stubResponse("""
                {
                    "questionId": "%s",
                    "question": "%s"
                }
                """.formatted(
                NEXT_QUESTION_ID,
                NEXT_QUESTION
        ));

        assertInvalidResponse();
    }

    @Test
    void shouldRejectIncorrectParentQuestionId() {

        stubResponse("""
                {
                    "parentQuestionId": "%s",
                    "followUp": true,
                    "question": "%s"
                }
                """.formatted(
                UUID.randomUUID(),
                FOLLOW_UP_QUESTION
        ));

        assertInvalidResponse();
    }

    @Test
    void shouldRejectCurrentQuestionAsNextMainQuestion() {

        stubResponse("""
                {
                    "questionId": "%s",
                    "followUp": false,
                    "question": "%s"
                }
                """.formatted(
                CURRENT_QUESTION_ID,
                NEXT_QUESTION
        ));

        assertInvalidResponse();
    }

    @Test
    void shouldRejectMissingNextQuestionIdWithQuestionText() {

        stubResponse("""
                {
                    "followUp": false,
                    "question": "Explain Java streams."
                }
                """);

        assertInvalidResponse();
    }

    @Test
    void shouldRejectBlankQuestionText() {

        stubResponse("""
                {
                    "questionId": "%s",
                    "followUp": false,
                    "question": " "
                }
                """.formatted(
                NEXT_QUESTION_ID
        ));

        assertInvalidResponse();
    }

    @Test
    void shouldRejectEmptyResponse() {

        mockServer.expect(requestTo(ENDPOINT))
                .andRespond(withNoContent());

        assertInvalidResponse();
    }

    @Test
    void shouldRejectBlankAnswer() {

        NextQuestionRequest request =
                new NextQuestionRequest(
                        INTERVIEW_SESSION_ID,
                        CURRENT_QUESTION_ID,
                        " "
                );

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> nextQuestionClient
                                .getNextQuestion(request)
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
                        () -> nextQuestionClient
                                .getNextQuestion(null)
                );

        assertEquals(
                InterviewSessionException.Code.INVALID_REQUEST,
                exception.getCode()
        );
    }

    @Test
    void shouldHandleAiHttpFailure() {

        mockServer.expect(requestTo(ENDPOINT))
                .andRespond(
                        withStatus(
                                HttpStatus.INTERNAL_SERVER_ERROR
                        ).body("Internal AI failure")
                );

        assertInvalidResponse();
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
                        this::getNextQuestion
                );

        assertEquals(
                InterviewSessionException.Code.SERVICE_UNAVAILABLE,
                exception.getCode()
        );

        assertNull(exception.getCause());
    }

    @Test
    void shouldRejectInvalidQuestionIdFormat() {

        stubResponse("""
                {
                    "questionId": "invalid-question-id",
                    "followUp": false,
                    "question": "Explain Java streams."
                }
                """);

        assertInvalidResponse();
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

    private NextQuestionResponse getNextQuestion() {

        return nextQuestionClient.getNextQuestion(
                createRequest()
        );
    }

    private NextQuestionRequest createRequest() {

        return new NextQuestionRequest(
                INTERVIEW_SESSION_ID,
                CURRENT_QUESTION_ID,
                ANSWER
        );
    }

    private void assertInvalidResponse() {

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        this::getNextQuestion
                );

        assertEquals(
                InterviewSessionException.Code
                        .NEXT_QUESTION_REQUEST_FAILED,
                exception.getCode()
        );

        assertNull(exception.getCause());
    }
}