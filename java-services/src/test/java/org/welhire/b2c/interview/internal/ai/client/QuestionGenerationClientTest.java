package org.welhire.b2c.interview.internal.ai.client;

import org.bson.types.ObjectId;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.ResourceAccessException;
import org.welhire.b2c.interview.exceptions.QuestionGenerationException;
import org.welhire.b2c.interview.internal.ai.dto.JdBasedQuestionGenerationRequest;
import org.welhire.b2c.interview.internal.ai.dto.QuestionGenerationResponse;
import org.welhire.b2c.interview.internal.ai.dto.RoleBasedQuestionGenerationRequest;
import org.welhire.b2c.interview.internal.ai.mock.MockQuestionGenerationApi;

import java.net.URI;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QuestionGenerationClientTest {

    private static final String CV_ID = "0123456789abcdef01234567";

    private static final String JD_ID = new ObjectId().toHexString();

    private static final URI ROLE_BASED_ENDPOINT =
            URI.create("https://mock.invalid/role-based/");

    private static final URI JD_BASED_ENDPOINT =
            URI.create("https://mock.invalid/jd-based/");

    private static ValidatorFactory validatorFactory;

    @Mock
    private QuestionGenerationApi questionGenerationApi;

    private QuestionGenerationClient questionGenerationClient;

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

        questionGenerationClient =
                new QuestionGenerationClient(
                        questionGenerationApi,
                        ROLE_BASED_ENDPOINT,
                        JD_BASED_ENDPOINT,
                        validatorFactory.getValidator()
                );
    }

    @Test
    void shouldGenerateRoleBasedQuestions() {

        RoleBasedQuestionGenerationRequest request =
                createRoleBasedRequest();

        when(questionGenerationApi.generateRoleBased(
                ROLE_BASED_ENDPOINT,
                request
        )).thenReturn(createAiResponse());

        QuestionGenerationResponse response =
                questionGenerationClient.generateRoleBased(request);

        assertNotNull(response);

        assertEquals(
                2,
                response.technicalSkillQuestions().size()
        );

        assertEquals(
                1,
                response.softSkillQuestions().size()
        );

        assertEquals(
                1,
                response.behavioralCompetencyQuestions().size()
        );

        verify(questionGenerationApi).generateRoleBased(
                ROLE_BASED_ENDPOINT,
                request
        );
    }

    @Test
    void shouldGenerateJdBasedQuestions() {

        JdBasedQuestionGenerationRequest request =
                createJdBasedRequest();

        when(questionGenerationApi.generateJdBased(
                JD_BASED_ENDPOINT,
                request
        )).thenReturn(createAiResponse());

        QuestionGenerationResponse response =
                questionGenerationClient.generateJdBased(request);

        assertNotNull(response);

        assertFalse(
                response.technicalSkillQuestions().isEmpty()
        );

        verify(questionGenerationApi).generateJdBased(
                JD_BASED_ENDPOINT,
                request
        );
    }

    @Test
    void shouldRejectNullRoleBasedRequest() {

        QuestionGenerationException exception = assertThrows(
                QuestionGenerationException.class,
                () -> questionGenerationClient.generateRoleBased(null)
        );

        assertEquals(
                QuestionGenerationException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(questionGenerationApi);
    }

    @Test
    void shouldRejectNullJdBasedRequest() {

        QuestionGenerationException exception = assertThrows(
                QuestionGenerationException.class,
                () -> questionGenerationClient.generateJdBased(null)
        );

        assertEquals(
                QuestionGenerationException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(questionGenerationApi);
    }

    @Test
    void shouldRejectInvalidExperienceRange() {

        RoleBasedQuestionGenerationRequest request =
                new RoleBasedQuestionGenerationRequest(
                        CV_ID,
                        "UI Engineer",
                        5,
                        3,
                        List.of("React")
                );

        QuestionGenerationException exception = assertThrows(
                QuestionGenerationException.class,
                () -> questionGenerationClient.generateRoleBased(request)
        );

        assertEquals(
                QuestionGenerationException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(questionGenerationApi);
    }

    @Test
    void shouldRejectEmptySelectedSkills() {

        JdBasedQuestionGenerationRequest request =
                new JdBasedQuestionGenerationRequest(
                        CV_ID,
                        JD_ID,
                        List.of()
                );

        QuestionGenerationException exception = assertThrows(
                QuestionGenerationException.class,
                () -> questionGenerationClient.generateJdBased(request)
        );

        assertEquals(
                QuestionGenerationException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(questionGenerationApi);
    }

    @Test
    void shouldRejectDuplicateSelectedSkills() {

        RoleBasedQuestionGenerationRequest request =
                new RoleBasedQuestionGenerationRequest(
                        CV_ID,
                        "UI Engineer",
                        3,
                        5,
                        List.of("React", "react")
                );

        QuestionGenerationException exception = assertThrows(
                QuestionGenerationException.class,
                () -> questionGenerationClient.generateRoleBased(request)
        );

        assertEquals(
                QuestionGenerationException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(questionGenerationApi);
    }

    @Test
    void shouldRejectNullAiResponse() {

        RoleBasedQuestionGenerationRequest request =
                createRoleBasedRequest();

        when(questionGenerationApi.generateRoleBased(
                ROLE_BASED_ENDPOINT,
                request
        )).thenReturn(null);

        QuestionGenerationException exception = assertThrows(
                QuestionGenerationException.class,
                () -> questionGenerationClient.generateRoleBased(request)
        );

        assertEquals(
                QuestionGenerationException.Code.INVALID_RESPONSE,
                exception.getCode()
        );
    }

    @Test
    void shouldRejectEmptyGeneratedQuestions() {

        JdBasedQuestionGenerationRequest request =
                createJdBasedRequest();

        QuestionGenerationResponse aiResponse =
                new QuestionGenerationResponse(
                        List.of(),
                        List.of(),
                        List.of(),
                        null
                );

        when(questionGenerationApi.generateJdBased(
                JD_BASED_ENDPOINT,
                request
        )).thenReturn(aiResponse);

        QuestionGenerationException exception = assertThrows(
                QuestionGenerationException.class,
                () -> questionGenerationClient.generateJdBased(request)
        );

        assertEquals(
                QuestionGenerationException.Code.INVALID_RESPONSE,
                exception.getCode()
        );
    }

    @Test
    void shouldRejectQuestionWithoutEvaluationCriteria() {

        RoleBasedQuestionGenerationRequest request =
                createRoleBasedRequest();

        QuestionGenerationResponse.Question question =
                new QuestionGenerationResponse.Question(
                        "Explain React component lifecycle.",
                        List.of("React"),
                        List.of()
                );

        QuestionGenerationResponse aiResponse =
                new QuestionGenerationResponse(
                        List.of(question),
                        List.of(),
                        List.of(),
                        null
                );

        when(questionGenerationApi.generateRoleBased(
                ROLE_BASED_ENDPOINT,
                request
        )).thenReturn(aiResponse);

        QuestionGenerationException exception = assertThrows(
                QuestionGenerationException.class,
                () -> questionGenerationClient.generateRoleBased(request)
        );

        assertEquals(
                QuestionGenerationException.Code.INVALID_RESPONSE,
                exception.getCode()
        );
    }

    @Test
    void shouldHandleAiConnectionFailureWithoutRetry() {

        JdBasedQuestionGenerationRequest request =
                createJdBasedRequest();

        when(questionGenerationApi.generateJdBased(
                JD_BASED_ENDPOINT,
                request
        )).thenThrow(
                new ResourceAccessException(
                        "Connection failed"
                )
        );

        QuestionGenerationException exception = assertThrows(
                QuestionGenerationException.class,
                () -> questionGenerationClient.generateJdBased(request)
        );

        assertEquals(
                QuestionGenerationException.Code.CONNECTION_FAILED,
                exception.getCode()
        );

        verify(questionGenerationApi, times(1))
                .generateJdBased(
                        JD_BASED_ENDPOINT,
                        request
                );
    }

    private RoleBasedQuestionGenerationRequest createRoleBasedRequest() {

        return new RoleBasedQuestionGenerationRequest(
                CV_ID,
                "UI Engineer",
                3,
                5,
                List.of(
                        "React",
                        "JavaScript",
                        "TypeScript",
                        "Testing",
                        "GraphQL"
                )
        );
    }

    private JdBasedQuestionGenerationRequest createJdBasedRequest() {

        return new JdBasedQuestionGenerationRequest(
                CV_ID,
                JD_ID,
                List.of(
                        "React",
                        "TypeScript",
                        "Next.js",
                        "Testing",
                        "GraphQL"
                )
        );
    }

    private QuestionGenerationResponse createAiResponse() {

        return new MockQuestionGenerationApi()
                .generateRoleBased(
                        ROLE_BASED_ENDPOINT,
                        createRoleBasedRequest()
                );
    }
}