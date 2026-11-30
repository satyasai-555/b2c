package org.welhire.b2c.interview.internal.service;

import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.client.NextQuestionClient;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionRequest;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionResponse;
import org.welhire.b2c.interview.internal.document.InterviewAnswerDocument;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;
import org.welhire.b2c.interview.internal.mapper.InterviewAnswerMapper;
import org.welhire.b2c.interview.internal.mapper.InterviewQuestionsMapper;
import org.welhire.b2c.interview.internal.model.AnswerSubmissionToken;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewAnswerRepository;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.web.dto.InterviewAnswerRequestDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewProgressResponseDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewQuestionResponseDto;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Slf4j
@Service
public class InterviewQuestionService {

    private final InterviewSessionRepository interviewSessionRepository;
    private final InterviewQuestionsRepository interviewQuestionsRepository;
    private final InterviewAnswerRepository interviewAnswerRepository;
    private final InterviewQuestionsMapper interviewQuestionsMapper;
    private final InterviewAnswerMapper interviewAnswerMapper;
    private final ObjectProvider<NextQuestionClient> nextQuestionClientProvider;
    private final Validator validator;
    private final TransactionTemplate transactionTemplate;

    public InterviewQuestionService(
            InterviewSessionRepository interviewSessionRepository,
            InterviewQuestionsRepository interviewQuestionsRepository,
            InterviewAnswerRepository interviewAnswerRepository,
            InterviewQuestionsMapper interviewQuestionsMapper,
            InterviewAnswerMapper interviewAnswerMapper,
            ObjectProvider<NextQuestionClient> nextQuestionClientProvider,
            Validator validator,
            @Qualifier("transactionManager")
            PlatformTransactionManager transactionManager
    ) {

        this.interviewSessionRepository =
                interviewSessionRepository;
        this.interviewQuestionsRepository =
                interviewQuestionsRepository;
        this.interviewAnswerRepository =
                interviewAnswerRepository;
        this.interviewQuestionsMapper =
                interviewQuestionsMapper;
        this.interviewAnswerMapper =
                interviewAnswerMapper;
        this.nextQuestionClientProvider =
                nextQuestionClientProvider;
        this.validator = validator;
        this.transactionTemplate =
                new TransactionTemplate(transactionManager);
    }

    public InterviewProgressResponseDto getCurrentQuestion(
            String candidateId,
            String interviewSessionId
    ) {

        return execute(
                "GET_CURRENT_QUESTION",
                candidateId,
                interviewSessionId,
                () -> transactionTemplate.execute(
                        status -> toProgress(
                                loadState(
                                        candidateId,
                                        interviewSessionId
                                )
                        )
                )
        );
    }

    public InterviewProgressResponseDto submitAnswer(
            String candidateId,
            String interviewSessionId,
            InterviewAnswerRequestDto request
    ) {

        return execute(
                "SUBMIT_ANSWER",
                candidateId,
                interviewSessionId,
                () -> {

                    if (TransactionSynchronizationManager
                            .isActualTransactionActive()) {

                        throw persistenceFailure(
                                "Answer submission cannot run inside an existing transaction"
                        );
                    }

                    validateRequest(request);

                    PreparedDecision prepared =
                            transactionTemplate.execute(
                                    status -> prepareDecision(
                                            candidateId,
                                            interviewSessionId,
                                            request
                                    )
                            );

                    if (prepared.replay() != null) {

                        return prepared.replay();
                    }

                    NextQuestionResponse response;

                    try {

                        NextQuestionClient client =
                                nextQuestionClientProvider
                                        .getIfAvailable();

                        if (client == null) {

                            throw new InterviewSessionException(
                                    InterviewSessionException.Code
                                            .SERVICE_UNAVAILABLE,
                                    "AI next question integration is unavailable"
                            );
                        }

                        /*
                         * No PostgreSQL transaction or row lock
                         * is held during this HTTP call.
                         */
                        response = client.getNextQuestion(
                                prepared.request()
                        );

                    } catch (RuntimeException exception) {

                        releaseFailedDecision(
                                candidateId,
                                interviewSessionId,
                                prepared
                        );

                        throw exception;
                    }

                    /*
                     * If persistence fails after AI succeeds,
                     * retain the claim unless the decision has
                     * already been durably applied.
                     */
                    return transactionTemplate.execute(
                            status -> applyDecision(
                                    candidateId,
                                    interviewSessionId,
                                    prepared,
                                    response
                            )
                    );
                }
        );
    }

    private PreparedDecision prepareDecision(
            String candidateId,
            String interviewSessionId,
            InterviewAnswerRequestDto request
    ) {

        State state =
                loadState(
                        candidateId,
                        interviewSessionId
                );

        var question =
                state.questions().get(request.questionId());

        if (question == null) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code
                            .QUESTION_NOT_FOUND,
                    "Interview question not found"
            );
        }

        String activeQuestionId =
                state.document().getCurrentQuestionId();

        Turn activeTurn = currentTurn(state);

        boolean matchesCurrentTurn =
                Objects.equals(
                        activeQuestionId,
                        request.questionId()
                )
                        && activeTurn != null
                        && activeTurn.answerToken()
                        .equals(request.answerToken());

        /*
         * Handle replay of an answer submitted for an earlier
         * main question or follow-up.
         */
        if (!matchesCurrentTurn) {

            validateReplay(state, request);

            return new PreparedDecision(
                    null,
                    null,
                    toProgress(state)
            );
        }

        InterviewAnswerDocument answer =
                state.answers().get(activeQuestionId);

        String submittedAnswer =
                normalizeAnswer(request.answerText());

        String storedAnswer =
                activeTurn.answerText();

        if (storedAnswer != null
                && submittedAnswer != null
                && !storedAnswer.equals(submittedAnswer)) {

            throw answerAlreadySubmitted();
        }

        String effectiveAnswer =
                storedAnswer != null
                        ? storedAnswer
                        : submittedAnswer;

        if (effectiveAnswer == null) {

            throw invalidRequest(
                    "Interview answer is required"
            );
        }

        if (answer != null
                && answer.getDecisionAttemptId() != null) {

            throw decisionInProgress();
        }

        ensureInProgress(state.session());

        UUID attemptId = UUID.randomUUID();

        Instant submittedAt = Instant.now();

        if (answer == null) {

            answer = interviewAnswerMapper.toDocument(
                    state.session(),
                    question,
                    effectiveAnswer,
                    submittedAt
            );

            answer.setDecisionAttemptId(attemptId);

            interviewAnswerRepository.insert(answer);

        } else {

            /*
             * A new answer can only be recorded against
             * the last unanswered embedded follow-up.
             */
            if (storedAnswer == null) {

                if (!activeTurn.followUp()) {

                    throw persistenceFailure(
                            "Main interview answer is inconsistent"
                    );
                }

                var followUp =
                        answer.getFollowUps().getLast();

                followUp.setAnswerText(effectiveAnswer);

                followUp.setSubmittedAt(submittedAt);
            }

            answer.setDecisionAttemptId(attemptId);

            interviewAnswerRepository.save(answer);
        }

        log.info(
                "Interview answer persisted and AI decision claimed. " +
                        "candidateId={}, interviewSessionId={}, " +
                        "questionId={}, followUp={}",
                candidateId,
                interviewSessionId,
                activeQuestionId,
                activeTurn.followUp()
        );

        NextQuestionRequest aiRequest =
                new NextQuestionRequest(
                        interviewSessionId,
                        activeQuestionId,
                        effectiveAnswer
                );

        return new PreparedDecision(
                aiRequest,
                attemptId,
                null
        );
    }

    private InterviewProgressResponseDto applyDecision(
            String candidateId,
            String interviewSessionId,
            PreparedDecision prepared,
            NextQuestionResponse response
    ) {

        State state =
                loadState(
                        candidateId,
                        interviewSessionId
                );

        String questionId =
                prepared.request().questionId();

        if (!questionId.equals(
                state.document().getCurrentQuestionId()
        )) {

            throw outOfSequence();
        }

        InterviewAnswerDocument answer =
                state.answers().get(questionId);

        Turn activeTurn =
                currentTurn(state);

        if (answer == null
                || activeTurn == null
                || !Objects.equals(
                prepared.attemptId(),
                answer.getDecisionAttemptId()
        )
                || !Objects.equals(
                prepared.request().answer(),
                activeTurn.answerText()
        )) {

            throw decisionInProgress();
        }

        if (response == null
                || response.followUp() == null) {

            throw invalidAiResponse();
        }

        if (response.followUp()) {

            applyFollowUp(
                    answer,
                    questionId,
                    response
            );

        } else {

            applyNextMainQuestion(
                    state,
                    response
            );
        }

        log.info(
                "AI question decision persisted. " +
                        "candidateId={}, interviewSessionId={}, " +
                        "questionId={}, followUp={}",
                candidateId,
                interviewSessionId,
                questionId,
                response.followUp()
        );

        return toProgress(
                loadState(
                        candidateId,
                        interviewSessionId
                )
        );
    }

    private void applyFollowUp(
            InterviewAnswerDocument answer,
            String questionId,
            NextQuestionResponse response
    ) {

        if (!questionId.equals(
                response.parentQuestionId()
        ) || response.questionId() != null
                || !hasText(response.question())) {

            throw invalidAiResponse();
        }

        var followUp =
                new InterviewAnswerDocument.FollowUp();

        followUp.setQuestion(
                response.question().strip()
        );

        followUp.setGeneratedAt(Instant.now());

        answer.getFollowUps().add(followUp);

        /*
         * Append the follow-up and release the claim
         * in the same versioned MongoDB write.
         */
        answer.setDecisionAttemptId(null);

        interviewAnswerRepository.save(answer);
    }

    private void applyNextMainQuestion(
            State state,
            NextQuestionResponse response
    ) {

        if (response.parentQuestionId() != null) {

            throw invalidAiResponse();
        }

        String nextQuestionId =
                response.questionId();

        if (nextQuestionId == null) {

            if (hasText(response.question())) {

                throw invalidAiResponse();
            }

            /*
             * AI has finished question execution.
             * No question count calculation is required.
             */
            state.document().setCurrentQuestionId(null);

            state.document()
                    .setQuestionExecutionCompleted(true);

        } else {

            var nextQuestion =
                    state.questions().get(nextQuestionId);

            /*
             * The next main question must exist in the
             * originally generated set and must not have
             * been answered already.
             */
            if (nextQuestion == null
                    || state.answers()
                    .containsKey(nextQuestionId)
                    || !hasText(response.question())
                    || !nextQuestion.getQuestion().strip()
                    .equals(response.question().strip())) {

                throw invalidAiResponse();
            }

            state.document()
                    .setCurrentQuestionId(nextQuestionId);

            state.document()
                    .setQuestionExecutionCompleted(false);
        }

        /*
         * This is the authoritative main-question transition.
         * No second completion flag in the answer document
         * needs to be updated.
         */
        interviewQuestionsRepository.save(
                state.document()
        );
    }

    private State loadState(
            String candidateId,
            String interviewSessionId
    ) {

        InterviewSession session =
                requireSession(
                        candidateId,
                        interviewSessionId
                );

        validateActiveSession(session);

        InterviewQuestionsDocument document =
                interviewQuestionsRepository
                        .findById(interviewSessionId)
                        .orElseThrow(
                                () -> persistenceFailure(
                                        "Generated interview questions are unavailable"
                                )
                        );

        validateQuestionDocument(
                session,
                document
        );

        Map<String, InterviewQuestionsDocument.Question>
                questions = new HashMap<>();

        Set<Integer> sequences = new HashSet<>();

        for (var question : document.getQuestions()) {

            if (question == null
                    || question.getQuestionId() == null
                    || !question.getQuestionId().matches("[0-9a-f]{24}")
                    || question.getSequenceNumber() == null
                    || question.getSequenceNumber() < 1
                    || question.getSequenceNumber()
                    > session.totalQuestions()
                    || question.getCategory() == null
                    || question.getSkills() == null
                    || question.getKeyCriterionChecklist() == null
                    || !hasText(question.getQuestion())
                    || !sequences.add(
                    question.getSequenceNumber()
            )
                    || questions.put(
                    question.getQuestionId(),
                    question
            ) != null) {

                throw persistenceFailure(
                        "Generated interview questions are inconsistent"
                );
            }
        }

        if (document.getCurrentQuestionId() != null
                && !questions.containsKey(
                document.getCurrentQuestionId()
        )) {

            throw persistenceFailure(
                    "Active interview question is invalid"
            );
        }

        Map<String, InterviewAnswerDocument> answers =
                new HashMap<>();

        var storedAnswers =
                interviewAnswerRepository
                        .findByInterviewSessionIdAndCandidateIdOrderBySequenceNumberAsc(
                                interviewSessionId,
                                candidateId
                        );

        for (var answer : storedAnswers) {

            validateStoredAnswer(
                    session,
                    document,
                    questions,
                    answer
            );

            if (answers.put(
                    answer.getQuestionId(),
                    answer
            ) != null) {

                throw persistenceFailure(
                        "Duplicate interview answers exist"
                );
            }
        }

        if (!answers.isEmpty()
                && session.status() == InterviewStatus.STARTED) {

            ensureInProgress(session);

            session = requireSession(
                    candidateId,
                    interviewSessionId
            );

            if (session.status()
                    != InterviewStatus.IN_PROGRESS) {

                throw persistenceFailure(
                        "Unable to recover interview status"
                );
            }
        }

        return new State(
                session,
                document,
                questions,
                answers
        );
    }

    private void validateQuestionDocument(
            InterviewSession session,
            InterviewQuestionsDocument document
    ) {

        if (!session.interviewSessionId().equals(
                document.getInterviewSessionId()
        ) || !session.candidateId().equals(
                document.getCandidateId()
        ) || session.interviewType()
                != document.getInterviewType()
                || session.totalQuestions() == null
                || session.totalQuestions() <= 0
                || document.getQuestions() == null
                || document.getQuestions().size()
                != session.totalQuestions()
                || document.getVersion() == null
                || document.isQuestionExecutionCompleted()
                != (document.getCurrentQuestionId() == null)) {

            throw persistenceFailure(
                    "Interview question execution state is inconsistent"
            );
        }
    }

    private void validateStoredAnswer(
            InterviewSession session,
            InterviewQuestionsDocument document,
            Map<String, InterviewQuestionsDocument.Question> questions,
            InterviewAnswerDocument answer
    ) {

        if (answer == null
                || answer.getQuestionId() == null
                || !answer.getQuestionId().matches("[0-9a-f]{24}")
                || !session.interviewSessionId().equals(
                answer.getInterviewSessionId()
        )
                || !session.candidateId().equals(
                answer.getCandidateId()
        )
                || !hasText(answer.getAnswerText())
                || answer.getSubmittedAt() == null
                || answer.getVersion() == null
                || answer.getFollowUps() == null) {

            throw persistenceFailure(
                    "Persisted interview answer is inconsistent"
            );
        }

        var parentQuestion =
                questions.get(answer.getQuestionId());

        if (parentQuestion == null
                || !Objects.equals(
                parentQuestion.getSequenceNumber(),
                answer.getSequenceNumber()
        )) {

            throw persistenceFailure(
                    "Interview answer question association is invalid"
            );
        }

        boolean active =
                answer.getQuestionId().equals(
                        document.getCurrentQuestionId()
                );

        var followUps = answer.getFollowUps();

        for (int index = 0;
             index < followUps.size();
             index++) {

            var followUp = followUps.get(index);

            if (followUp == null
                    || !hasText(followUp.getQuestion())
                    || followUp.getGeneratedAt() == null) {

                throw persistenceFailure(
                        "Persisted follow-up question is inconsistent"
                );
            }

            boolean answered =
                    hasText(followUp.getAnswerText());

            boolean last =
                    index == followUps.size() - 1;

            if (answered == (followUp.getSubmittedAt() == null)
                    || (!answered
                    && (!last || !active))
                    || (!answered
                    && followUp.getAnswerText() != null)
                    || (!answered
                    && answer.getDecisionAttemptId() != null)) {

                throw persistenceFailure(
                        "Persisted follow-up answer is inconsistent"
                );
            }
        }
    }

    private Turn currentTurn(State state) {

        String currentQuestionId =
                state.document().getCurrentQuestionId();

        if (currentQuestionId == null) {

            return null;
        }

        var question =
                state.questions().get(currentQuestionId);

        var answer =
                state.answers().get(currentQuestionId);

        if (answer == null
                || answer.getFollowUps().isEmpty()) {

            return new Turn(

                    question.getQuestion(),

                    false,

                    AnswerSubmissionToken.mainQuestion(
                            currentQuestionId
                    ),

                    answer == null
                            ? null
                            : answer.getAnswerText()
            );
        }

        int listPosition =
                answer.getFollowUps().size() - 1;

        var followUp =
                answer.getFollowUps().getLast();

        return new Turn(

                followUp.getQuestion(),

                true,

                AnswerSubmissionToken.followUp(
                        currentQuestionId,
                        listPosition
                ),

                followUp.getAnswerText()
        );
    }

    private void validateReplay(
            State state,
            InterviewAnswerRequestDto request
    ) {

        InterviewAnswerDocument answer =
                state.answers().get(request.questionId());

        if (answer == null) {

            throw outOfSequence();
        }

        String previouslyStoredAnswer = null;

        if (AnswerSubmissionToken.mainQuestion(
                request.questionId()
        ).equals(request.answerToken())) {

            previouslyStoredAnswer =
                    answer.getAnswerText();

        } else {

            for (int index = 0;
                 index < answer.getFollowUps().size();
                 index++) {

                UUID token =
                        AnswerSubmissionToken.followUp(
                                request.questionId(),
                                index
                        );

                if (token.equals(request.answerToken())) {

                    previouslyStoredAnswer =
                            answer.getFollowUps()
                                    .get(index)
                                    .getAnswerText();

                    break;
                }
            }
        }

        if (!hasText(previouslyStoredAnswer)) {

            throw outOfSequence();
        }

        String submittedAnswer =
                normalizeAnswer(request.answerText());

        if (submittedAnswer != null
                && !previouslyStoredAnswer.equals(
                submittedAnswer
        )) {

            throw answerAlreadySubmitted();
        }
    }

    private InterviewProgressResponseDto toProgress(
            State state
    ) {

        String currentQuestionId =
                state.document().getCurrentQuestionId();

        int answeredQuestions =
                state.answers().size();

        if (currentQuestionId != null
                && state.answers()
                .containsKey(currentQuestionId)) {

            answeredQuestions--;
        }

        InterviewQuestionResponseDto currentQuestion =
                null;

        Turn activeTurn =
                currentTurn(state);

        if (activeTurn != null) {

            var parent =
                    state.questions().get(
                            currentQuestionId
                    );

            if (!activeTurn.followUp()) {

                currentQuestion =
                        interviewQuestionsMapper
                                .toResponseDto(parent);

            } else {

                currentQuestion =
                        new InterviewQuestionResponseDto(

                                parent.getQuestionId(),

                                parent.getSequenceNumber(),

                                parent.getCategory(),

                                activeTurn.question(),

                                parent.getSkills(),

                                true,

                                activeTurn.answerToken()
                        );
            }
        }

        boolean nextQuestionDecisionPending =
                activeTurn != null
                        && hasText(
                        activeTurn.answerText()
                );

        return new InterviewProgressResponseDto(

                state.session().interviewSessionId(),

                state.session().status(),

                state.session().totalQuestions(),

                answeredQuestions,

                state.document()
                        .isQuestionExecutionCompleted(),

                currentQuestion,

                nextQuestionDecisionPending
        );
    }

    private void releaseFailedDecision(
            String candidateId,
            String interviewSessionId,
            PreparedDecision prepared
    ) {

        try {

            transactionTemplate.executeWithoutResult(
                    status -> {

                        requireSession(
                                candidateId,
                                interviewSessionId
                        );

                        var answer =
                                interviewAnswerRepository
                                        .findById(
                                                prepared.request()
                                                        .questionId()
                                        )
                                        .orElse(null);

                        if (answer == null
                                || !candidateId.equals(
                                answer.getCandidateId()
                        )
                                || !interviewSessionId.equals(
                                answer.getInterviewSessionId()
                        )
                                || !Objects.equals(
                                prepared.attemptId(),
                                answer.getDecisionAttemptId()
                        )) {

                            return;
                        }

                        answer.setDecisionAttemptId(null);

                        interviewAnswerRepository.save(
                                answer
                        );
                    }
            );

            log.info(
                    "Failed AI decision claim released. " +
                            "candidateId={}, interviewSessionId={}, questionId={}",
                    candidateId,
                    interviewSessionId,
                    prepared.request().questionId()
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unable to release failed AI decision claim. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "questionId={}, exceptionType={}",
                    candidateId,
                    interviewSessionId,
                    prepared.request().questionId(),
                    exception.getClass().getSimpleName()
            );
        }
    }

    private InterviewSession requireSession(
            String candidateId,
            String interviewSessionId
    ) {

        return interviewSessionRepository
                .findByInterviewSessionIdAndCandidateIdForUpdate(
                        interviewSessionId,
                        candidateId
                )
                .orElseThrow(
                        () -> new InterviewSessionException(
                                InterviewSessionException.Code
                                        .INTERVIEW_SESSION_NOT_FOUND,
                                "Interview session not found"
                        )
                );
    }

    private void validateActiveSession(
            InterviewSession session
    ) {

        if (session.status() != InterviewStatus.STARTED
                && session.status()
                != InterviewStatus.IN_PROGRESS) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code
                            .INVALID_SESSION_STATUS,
                    "Interview question execution is unavailable"
            );
        }
    }

    private void ensureInProgress(
            InterviewSession session
    ) {

        if (session.status()
                == InterviewStatus.IN_PROGRESS) {

            return;
        }

        int affectedRows =
                interviewSessionRepository.markInProgress(

                        session.interviewSessionId(),

                        session.candidateId(),

                        Instant.now()
                );

        if (affectedRows != 1) {

            throw persistenceFailure(
                    "Unable to update interview status"
            );
        }
    }

    private void validateRequest(
            InterviewAnswerRequestDto request
    ) {

        if (request == null
                || !validator.validate(request)
                .isEmpty()) {

            throw invalidRequest(
                    "Invalid interview answer request"
            );
        }
    }

    private String normalizeAnswer(
            String answerText
    ) {

        if (answerText == null) {

            return null;
        }

        if (answerText.isBlank()) {

            throw invalidRequest(
                    "Interview answer cannot be blank"
            );
        }

        return answerText.strip();
    }

    private boolean hasText(String value) {

        return value != null && !value.isBlank();
    }

    private <T> T execute(
            String operation,
            String candidateId,
            String interviewSessionId,
            Supplier<T> action
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating interview question operation. " +
                        "operation={}, candidateId={}, interviewSessionId={}",
                operation,
                candidateId,
                interviewSessionId
        );

        try {

            if (candidateId == null || !candidateId.matches("[0-9a-f]{24}")) {

                throw new AccessDeniedException(
                        "Candidate identity is required"
                );
            }

            if (interviewSessionId == null || !interviewSessionId.matches("[0-9a-f]{24}")) {

                throw invalidRequest(
                        "Interview session ID is required"
                );
            }

            T response = action.get();

            log.info(
                    "Interview question operation completed. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    elapsedMillis(startTime)
            );

            return response;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "Interview question operation failed. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, errorCode={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (AccessDeniedException exception) {

            log.warn(
                    "Interview question access denied. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (OptimisticLockingFailureException exception) {

            log.warn(
                    "Concurrent interview question update rejected. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    elapsedMillis(startTime)
            );

            throw decisionInProgress();

        } catch (DataAccessException exception) {

            log.error(
                    "Interview question persistence failed. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, exceptionType={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw persistenceFailure(
                    "Unable to process interview question"
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected interview question operation failure. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, exceptionType={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw exception;
        }
    }

    private InterviewSessionException invalidRequest(
            String message
    ) {

        return new InterviewSessionException(
                InterviewSessionException.Code.INVALID_REQUEST,
                message
        );
    }

    private InterviewSessionException outOfSequence() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .QUESTION_OUT_OF_SEQUENCE,
                "Submitted question is not currently active"
        );
    }

    private InterviewSessionException answerAlreadySubmitted() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .ANSWER_ALREADY_SUBMITTED,
                "A different answer has already been submitted"
        );
    }

    private InterviewSessionException decisionInProgress() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .NEXT_QUESTION_DECISION_IN_PROGRESS,
                "Next question decision is already being processed"
        );
    }

    private InterviewSessionException invalidAiResponse() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .NEXT_QUESTION_REQUEST_FAILED,
                "AI returned an invalid interview question"
        );
    }

    private InterviewSessionException persistenceFailure(
            String message
    ) {

        return new InterviewSessionException(
                InterviewSessionException.Code.PERSISTENCE_FAILED,
                message
        );
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }

    private record State(

            InterviewSession session,

            InterviewQuestionsDocument document,

            Map<String, InterviewQuestionsDocument.Question>
            questions,

            Map<String, InterviewAnswerDocument>
            answers
    ) {
    }

    private record Turn(

            String question,

            boolean followUp,

            UUID answerToken,

            String answerText
    ) {
    }

    private record PreparedDecision(

            NextQuestionRequest request,

            UUID attemptId,

            InterviewProgressResponseDto replay
    ) {
    }
}