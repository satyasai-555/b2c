package org.welhire.b2c.interview.internal.ai.mock;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.client.NextQuestionApi;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionRequest;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionResponse;
import org.welhire.b2c.interview.internal.document.InterviewAnswerDocument;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;
import org.welhire.b2c.interview.internal.repository.InterviewAnswerRepository;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;

import java.net.URI;
import java.util.Comparator;

@Slf4j
@RequiredArgsConstructor
public class MockNextQuestionApi implements NextQuestionApi {

    private final InterviewQuestionsRepository
            interviewQuestionsRepository;
    private final InterviewAnswerRepository
            interviewAnswerRepository;

    @Override
    public NextQuestionResponse getNextQuestion(
            URI uri,
            NextQuestionRequest request
    ) {

        log.info(
                "Processing mock AI next question request. " +
                        "interviewSessionId={}, questionId={}",
                request.interviewSessionId(),
                request.questionId()
        );

        InterviewQuestionsDocument document =
                interviewQuestionsRepository
                        .findById(request.interviewSessionId())
                        .orElseThrow(this::invalidQuestionContext);

        if (document.getQuestions() == null
                || document.getQuestions().isEmpty()) {

            throw invalidQuestionContext();
        }

        var currentQuestion =
                document.getQuestions()
                        .stream()
                        .filter(question ->
                                request.questionId().equals(
                                        question.getQuestionId()
                                )
                        )
                        .findFirst()
                        .orElseThrow(this::invalidQuestionContext);

        if (currentQuestion.getSequenceNumber() == 1) {

            InterviewAnswerDocument answer =
                    interviewAnswerRepository
                            .findById(request.questionId())
                            .orElseThrow(this::invalidQuestionContext);

            int generatedFollowUps =
                    answer.getFollowUps().size();

            if (generatedFollowUps == 0) {

                return new NextQuestionResponse(

                        null,

                        request.questionId(),

                        true,

                        "Can you explain your answer with a practical example?"
                );
            }

            if (generatedFollowUps == 1) {

                return new NextQuestionResponse(

                        null,

                        request.questionId(),

                        true,

                        "What challenges did you encounter while implementing this?"
                );
            }
        }

        var nextQuestion =
                document.getQuestions()
                        .stream()
                        .filter(question ->
                                question.getSequenceNumber()
                                        > currentQuestion.getSequenceNumber()
                        )
                        .min(
                                Comparator.comparingInt(
                                        InterviewQuestionsDocument
                                                .Question::getSequenceNumber
                                )
                        );

        if (nextQuestion.isEmpty()) {

            log.info(
                    "Mock AI interview questions exhausted. " +
                            "interviewSessionId={}, questionId={}",
                    request.interviewSessionId(),
                    request.questionId()
            );

            return new NextQuestionResponse(
                    null,
                    null,
                    false,
                    null
            );
        }

        var question = nextQuestion.get();

        return new NextQuestionResponse(

                question.getQuestionId(),

                null,

                false,

                question.getQuestion()
        );
    }

    private InterviewSessionException invalidQuestionContext() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .NEXT_QUESTION_REQUEST_FAILED,
                "Mock AI question context is unavailable"
        );
    }
}