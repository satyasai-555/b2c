package org.welhire.b2c.interview.internal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.mapper.InterviewSessionMapper;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.web.dto.InterviewProgressResponseDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewSessionResponseDto;

import java.time.Instant;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewLifecycleService {

    private final InterviewSessionRepository interviewSessionRepository;
    private final InterviewQuestionService interviewQuestionService;
    private final InterviewSessionMapper interviewSessionMapper;

    @Transactional(transactionManager = "transactionManager")
    public InterviewSessionResponseDto completeSession(
            String candidateId,
            String interviewSessionId
    ) {

        return execute(
                Operation.COMPLETE,
                candidateId,
                interviewSessionId
        );
    }

    @Transactional(transactionManager = "transactionManager")
    public InterviewSessionResponseDto terminateSession(
            String candidateId,
            String interviewSessionId
    ) {

        return execute(
                Operation.TERMINATE,
                candidateId,
                interviewSessionId
        );
    }

    private InterviewSession complete(
            InterviewSession session
    ) {

        String candidateId = session.candidateId();

        String interviewSessionId = session.interviewSessionId();

        if (session.status() == InterviewStatus.COMPLETED) {

            log.info(
                    "Interview already completed. " +
                            "candidateId={}, interviewSessionId={}",
                    candidateId,
                    interviewSessionId
            );

            return session;
        }

        if (session.status() != InterviewStatus.STARTED
                && session.status() != InterviewStatus.IN_PROGRESS) {

            throw invalidSessionStatus(
                    "Interview cannot be completed in its current status"
            );
        }

        InterviewProgressResponseDto progress =
                interviewQuestionService.getCurrentQuestion(
                        candidateId,
                        interviewSessionId
                );

        log.info(
                "Interview completion progress retrieved. " +
                        "candidateId={}, interviewSessionId={}, " +
                        "answeredQuestions={}, totalQuestions={}, " +
                        "questionExecutionCompleted={}, " +
                        "nextQuestionDecisionPending={}, " +
                        "currentQuestionAvailable={}",
                candidateId,
                interviewSessionId,
                progress.answeredQuestions(),
                progress.totalQuestions(),
                progress.allQuestionsAnswered(),
                progress.nextQuestionDecisionPending(),
                progress.currentQuestion() != null
        );

        if (!progress.allQuestionsAnswered()
                || progress.currentQuestion() != null
                || progress.nextQuestionDecisionPending()) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code
                            .INTERVIEW_ANSWERS_INCOMPLETE,
                    "Interview question execution is not completed"
            );
        }

        if (progress.status() != InterviewStatus.IN_PROGRESS) {

            throw invalidSessionStatus(
                    "Interview is not available for completion"
            );
        }

        log.info(
                "Interview question execution completion validated. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        Instant completedAt = Instant.now();

        int affectedRows =
                interviewSessionRepository.markCompleted(
                        interviewSessionId,
                        candidateId,
                        completedAt
                );

        validateAffectedRows(affectedRows);

        log.info(
                "Interview completion status updated. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        return requireUpdatedSession(
                candidateId,
                interviewSessionId,
                InterviewStatus.COMPLETED
        );
    }

    private InterviewSession terminate(
            InterviewSession session
    ) {

        String candidateId = session.candidateId();

        String interviewSessionId = session.interviewSessionId();

        if (session.status() == InterviewStatus.TERMINATED) {

            log.info(
                    "Interview already terminated. " +
                            "candidateId={}, interviewSessionId={}",
                    candidateId,
                    interviewSessionId
            );

            return session;
        }

        switch (session.status()) {

            case CONFIGURED,
                 START_FAILED,
                 STARTED,
                 IN_PROGRESS -> {
                // Termination permitted.
            }

            default -> throw invalidSessionStatus(
                    "Interview cannot be terminated in its current status"
            );
        }

        Instant terminatedAt = Instant.now();

        int affectedRows =
                interviewSessionRepository.markTerminated(
                        interviewSessionId,
                        candidateId,
                        terminatedAt
                );

        validateAffectedRows(affectedRows);

        log.info(
                "Interview termination status updated. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        return requireUpdatedSession(
                candidateId,
                interviewSessionId,
                InterviewStatus.TERMINATED
        );
    }

    private InterviewSession requireLockedSession(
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

    private InterviewSession requireUpdatedSession(
            String candidateId,
            String interviewSessionId,
            InterviewStatus expectedStatus
    ) {

        InterviewSession session =
                interviewSessionRepository
                        .findByInterviewSessionIdAndCandidateId(
                                interviewSessionId,
                                candidateId
                        )
                        .orElseThrow(
                                () -> new InterviewSessionException(
                                        InterviewSessionException.Code
                                                .PERSISTENCE_FAILED,
                                        "Updated interview session not found"
                                )
                        );

        if (session.status() != expectedStatus) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Interview status update could not be verified"
            );
        }

        return session;
    }

    private void validateAffectedRows(int affectedRows) {

        if (affectedRows != 1) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Unable to update interview lifecycle status"
            );
        }
    }

    private InterviewSessionResponseDto execute(
            Operation operation,
            String candidateId,
            String interviewSessionId
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating interview lifecycle operation. " +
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

                throw new InterviewSessionException(
                        InterviewSessionException.Code.INVALID_REQUEST,
                        "Interview session ID is required"
                );
            }

            InterviewSession session =
                    requireLockedSession(
                            candidateId,
                            interviewSessionId
                    );

            log.info(
                    "Interview lifecycle context retrieved. " +
                            "operation={}, candidateId={}, " +
                            "interviewSessionId={}, status={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    session.status()
            );

            InterviewSession updatedSession =
                    switch (operation) {

                        case COMPLETE -> complete(session);

                        case TERMINATE -> terminate(session);
                    };

            InterviewSessionResponseDto response =
                    interviewSessionMapper.toResponseDto(
                            updatedSession
                    );

            log.info(
                    "Interview lifecycle operation processed successfully. " +
                            "operation={}, candidateId={}, interviewSessionId={}, " +
                            "status={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    response.status(),
                    elapsedMillis(startTime)
            );

            return response;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "Interview lifecycle operation failed. " +
                            "operation={}, candidateId={}, interviewSessionId={}, " +
                            "errorCode={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (AccessDeniedException exception) {

            log.warn(
                    "Interview lifecycle operation access denied. " +
                            "operation={}, candidateId={}, interviewSessionId={}, " +
                            "durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (DataAccessException exception) {

            log.error(
                    "Interview lifecycle database operation failed. " +
                            "operation={}, candidateId={}, interviewSessionId={}, " +
                            "exceptionType={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Unable to update interview lifecycle",
                    exception
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected interview lifecycle operation failure. " +
                            "operation={}, candidateId={}, interviewSessionId={}, " +
                            "exceptionType={}, durationMs={}",
                    operation,
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw exception;
        }
    }

    private InterviewSessionException invalidSessionStatus(
            String message
    ) {

        return new InterviewSessionException(
                InterviewSessionException.Code.INVALID_SESSION_STATUS,
                message
        );
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }

    private enum Operation {
        COMPLETE,
        TERMINATE
    }
}