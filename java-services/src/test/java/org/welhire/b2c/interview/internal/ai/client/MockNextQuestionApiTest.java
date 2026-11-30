package org.welhire.b2c.interview.internal.ai.client;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionRequest;
import org.welhire.b2c.interview.internal.ai.mock.MockNextQuestionApi;
import org.welhire.b2c.interview.internal.document.InterviewAnswerDocument;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;
import org.welhire.b2c.interview.internal.repository.InterviewAnswerRepository;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;

import java.net.URI;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MockNextQuestionApiTest {

    private static final String SESSION_ID =
            new ObjectId().toHexString();

    private static final String FIRST_QUESTION_ID =
            new ObjectId().toHexString();

    private static final String SECOND_QUESTION_ID =
            new ObjectId().toHexString();

    private static final URI ENDPOINT =
            URI.create(
                    "https://mock.invalid/next-question/"
            );

    @Mock
    private InterviewQuestionsRepository
            interviewQuestionsRepository;

    private MockNextQuestionApi mockNextQuestionApi;
    @Mock
    private InterviewAnswerRepository interviewAnswerRepository;

    @BeforeEach
    void setUp() {

        mockNextQuestionApi =
                new MockNextQuestionApi(

                        interviewQuestionsRepository,

                        interviewAnswerRepository
                );
    }

    @Test
    void shouldReturnNextStoredQuestion() {

        stubQuestions();

        var answer =
                new InterviewAnswerDocument();

        answer.getFollowUps().add(
                new InterviewAnswerDocument.FollowUp()
        );

        answer.getFollowUps().add(
                new InterviewAnswerDocument.FollowUp()
        );

        when(
                interviewAnswerRepository.findById(
                        FIRST_QUESTION_ID
                )
        ).thenReturn(Optional.of(answer));

        var response =
                mockNextQuestionApi.getNextQuestion(
                        ENDPOINT,
                        createRequest(FIRST_QUESTION_ID)
                );

        assertFalse(response.followUp());

        assertEquals(
                SECOND_QUESTION_ID,
                response.questionId()
        );

        assertEquals(
                "Explain Spring Boot.",
                response.question()
        );

        assertNull(response.parentQuestionId());
    }

    @Test
    void shouldReturnNoQuestionWhenQuestionsAreExhausted() {

        stubQuestions();

        var response =
                mockNextQuestionApi.getNextQuestion(
                        ENDPOINT,
                        createRequest(SECOND_QUESTION_ID)
                );

        assertFalse(response.followUp());

        assertNull(response.questionId());

        assertNull(response.question());
    }

    @Test
    void shouldRejectUnknownQuestion() {

        stubQuestions();

        InterviewSessionException exception =
                assertThrows(
                        InterviewSessionException.class,
                        () -> mockNextQuestionApi.getNextQuestion(
                                ENDPOINT,
                                createRequest(new ObjectId().toHexString())
                        )
                );

        assertEquals(
                InterviewSessionException.Code
                        .NEXT_QUESTION_REQUEST_FAILED,
                exception.getCode()
        );
    }

    @Test
    void shouldReturnFirstFollowUp() {

        stubQuestions();

        var answer =
                new InterviewAnswerDocument();

        when(
                interviewAnswerRepository.findById(
                        FIRST_QUESTION_ID
                )
        ).thenReturn(Optional.of(answer));

        var response =
                mockNextQuestionApi.getNextQuestion(
                        ENDPOINT,
                        createRequest(FIRST_QUESTION_ID)
                );

        assertTrue(response.followUp());

        assertEquals(
                FIRST_QUESTION_ID,
                response.parentQuestionId()
        );

        assertNull(response.questionId());

        assertEquals(
                "Can you explain your answer with a practical example?",
                response.question()
        );
    }

    @Test
    void shouldReturnSecondFollowUp() {

        stubQuestions();

        var answer =
                new InterviewAnswerDocument();

        answer.getFollowUps().add(
                new InterviewAnswerDocument.FollowUp()
        );

        when(
                interviewAnswerRepository.findById(
                        FIRST_QUESTION_ID
                )
        ).thenReturn(Optional.of(answer));

        var response =
                mockNextQuestionApi.getNextQuestion(
                        ENDPOINT,
                        createRequest(FIRST_QUESTION_ID)
                );

        assertTrue(response.followUp());

        assertEquals(
                FIRST_QUESTION_ID,
                response.parentQuestionId()
        );

        assertEquals(
                "What challenges did you encounter while implementing this?",
                response.question()
        );
    }

    private void stubQuestions() {

        InterviewQuestionsDocument document =
                new InterviewQuestionsDocument();

        document.setInterviewSessionId(SESSION_ID);

        document.setQuestions(
                List.of(
                        createQuestion(
                                FIRST_QUESTION_ID,
                                1,
                                "Explain dependency injection."
                        ),
                        createQuestion(
                                SECOND_QUESTION_ID,
                                2,
                                "Explain Spring Boot."
                        )
                )
        );

        when(interviewQuestionsRepository.findById(
                SESSION_ID
        )).thenReturn(Optional.of(document));
    }

    private InterviewQuestionsDocument.Question createQuestion(
            String questionId,
            int sequenceNumber,
            String questionText
    ) {

        var question =
                new InterviewQuestionsDocument.Question();

        question.setQuestionId(questionId);

        question.setSequenceNumber(sequenceNumber);

        question.setQuestion(questionText);

        return question;
    }

    private NextQuestionRequest createRequest(
            String questionId
    ) {

        return new NextQuestionRequest(
                SESSION_ID,
                questionId,
                "Candidate answer"
        );
    }
}