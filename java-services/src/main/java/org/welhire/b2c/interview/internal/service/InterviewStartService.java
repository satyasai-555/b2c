package org.welhire.b2c.interview.internal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.welhire.b2c.cv.ParsedCvLookup;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.exceptions.QuestionGenerationException;
import org.welhire.b2c.interview.internal.ai.client.QuestionGenerationClient;
import org.welhire.b2c.interview.internal.ai.dto.QuestionGenerationResponse;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;
import org.welhire.b2c.interview.internal.mapper.InterviewQuestionsMapper;
import org.welhire.b2c.interview.internal.mapper.InterviewSessionMapper;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.repository.ParsedJdRepository;
import org.welhire.b2c.interview.internal.web.dto.InterviewStartResponseDto;
import org.welhire.b2c.shared.security.CandidateAccess;

import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewStartService {

    private final InterviewSessionRepository interviewSessionRepository;

    private final InterviewQuestionsRepository interviewQuestionsRepository;

    private final ParsedJdRepository parsedJdRepository;

    private final CandidateAccess candidateAccess;

    private final ParsedCvLookup parsedCvLookup;

    private final InterviewSessionMapper interviewSessionMapper;

    private final InterviewQuestionsMapper interviewQuestionsMapper;

    private final ObjectProvider<QuestionGenerationClient>
            questionGenerationClientProvider;

    public InterviewStartResponseDto startSession(
            String candidateId,
            String interviewSessionId
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating interview start. candidateId={}, interviewSessionId={}",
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
                    requireSession(candidateId, interviewSessionId);

            log.info(
                    "Interview session retrieved for start. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "cvId={}, jdId={}, interviewType={}, status={}",
                    candidateId,
                    interviewSessionId,
                    session.cvId(),
                    session.jdId(),
                    session.interviewType(),
                    session.status()
            );

            InterviewStartResponseDto response =
                    switch (session.status()) {

                        case CONFIGURED ->
                                startConfiguredSession(session);

                        case STARTING ->
                                recoverStartingSession(session);

                        case STARTED ->
                                buildResponse(
                                        session,
                                        requireQuestions(session)
                                );

                        default ->
                                throw invalidSessionStatus();
                    };

            log.info(
                    "Interview start completed successfully. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "status={}, totalQuestions={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    response.session().status(),
                    response.session().totalQuestions(),
                    elapsedMillis(startTime)
            );

            return response;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "Interview start failed. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "errorCode={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (QuestionGenerationException exception) {

            log.warn(
                    "Interview question generation failed. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "errorCode={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (AccessDeniedException exception) {

            log.warn(
                    "Interview start access denied. " +
                            "candidateId={}, interviewSessionId={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (DataAccessException exception) {

            log.error(
                    "Interview start database operation failed. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "exceptionType={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Unable to persist interview initialization",
                    exception
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected interview start failure. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "exceptionType={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw exception;
        }
    }

    private InterviewStartResponseDto startConfiguredSession(
            InterviewSession session
    ) {

        String candidateId = session.candidateId();

        String interviewSessionId = session.interviewSessionId();

        validateJdReference(session);

        QuestionGenerationClient client =
                questionGenerationClientProvider.getIfAvailable();

        if (client == null) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.SERVICE_UNAVAILABLE,
                    "Question generation service is unavailable"
            );
        }

        requireVerifiedCvAssociation(session);

        int affectedRows =
                interviewSessionRepository.markStarting(
                        interviewSessionId,
                        candidateId,
                        Instant.now()
                );

        if (affectedRows != 1) {

            log.info(
                    "Concurrent interview start detected. " +
                            "candidateId={}, interviewSessionId={}",
                    candidateId,
                    interviewSessionId
            );

            return resolveConcurrentStart(session);
        }

        log.info(
                "Interview session transitioned to STARTING. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        InterviewQuestionsDocument questionsDocument;

        try {

            log.info(
                    "Invoking synchronous question generation. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "cvId={}, jdId={}, interviewType={}",
                    candidateId,
                    interviewSessionId,
                    session.cvId(),
                    session.jdId(),
                    session.interviewType()
            );

            QuestionGenerationResponse aiResponse =
                    generateQuestions(client, session);

            questionsDocument =
                    interviewQuestionsMapper.toDocument(
                            session,
                            aiResponse,
                            Instant.now()
                    );

            validateQuestionsDocument(session, questionsDocument);

            log.info(
                    "Interview questions mapped successfully. " +
                            "candidateId={}, interviewSessionId={}, totalQuestions={}",
                    candidateId,
                    interviewSessionId,
                    questionsDocument.getQuestions().size()
            );

        } catch (RuntimeException exception) {

            // No MongoDB write has been attempted yet.
            markStartFailed(session);

            throw exception;
        }

        /*
         * Keep the session in STARTING if persistence fails.
         * A database timeout does not necessarily mean
         * the MongoDB insert was unsuccessful.
         */
        interviewQuestionsRepository.insert(questionsDocument);

        log.info(
                "Interview questions persisted successfully. " +
                        "candidateId={}, interviewSessionId={}, totalQuestions={}",
                candidateId,
                interviewSessionId,
                questionsDocument.getQuestions().size()
        );

        return finalizeStart(session, questionsDocument);
    }

    private QuestionGenerationResponse generateQuestions(
            QuestionGenerationClient client,
            InterviewSession session
    ) {

        return switch (session.interviewType()) {

            case ROLE_BASED ->
                    client.generateRoleBased(
                            interviewSessionMapper
                                    .toRoleBasedRequest(session)
                    );

            case JD_BASED ->
                    client.generateJdBased(
                            interviewSessionMapper
                                    .toJdBasedRequest(session)
                    );
        };
    }

    private InterviewStartResponseDto finalizeStart(
            InterviewSession session,
            InterviewQuestionsDocument questionsDocument
    ) {

        validateQuestionsDocument(session, questionsDocument);

        int totalQuestions =
                questionsDocument.getQuestions().size();

        int affectedRows =
                interviewSessionRepository.markStarted(
                        session.interviewSessionId(),
                        session.candidateId(),
                        totalQuestions,
                        Instant.now()
                );

        InterviewSession updatedSession =
                requireSession(
                        session.candidateId(),
                        session.interviewSessionId()
                );

        if (updatedSession.status() != InterviewStatus.STARTED) {

            throw invalidSessionStatus();
        }

        log.info(
                "Interview session finalized. " +
                        "candidateId={}, interviewSessionId={}, " +
                        "status={}, affectedRows={}, totalQuestions={}",
                updatedSession.candidateId(),
                updatedSession.interviewSessionId(),
                updatedSession.status(),
                affectedRows,
                totalQuestions
        );

        return buildResponse(
                updatedSession,
                questionsDocument
        );
    }

    private InterviewStartResponseDto resolveConcurrentStart(
            InterviewSession session
    ) {

        InterviewSession currentSession =
                requireSession(
                        session.candidateId(),
                        session.interviewSessionId()
                );

        return switch (currentSession.status()) {

            case STARTING ->
                    recoverStartingSession(currentSession);

            case STARTED ->
                    buildResponse(
                            currentSession,
                            requireQuestions(currentSession)
                    );

            default ->
                    throw invalidSessionStatus();
        };
    }

    private InterviewStartResponseDto recoverStartingSession(
            InterviewSession session
    ) {

        InterviewQuestionsDocument questionsDocument =
                interviewQuestionsRepository
                        .findByInterviewSessionIdAndCandidateId(
                                session.interviewSessionId(),
                                session.candidateId()
                        )
                        .orElseThrow(
                                () -> new InterviewSessionException(
                                        InterviewSessionException.Code
                                                .SESSION_START_IN_PROGRESS,
                                        "Interview initialization is in progress"
                                )
                        );

        log.info(
                "Persisted interview questions found during initialization. " +
                        "candidateId={}, interviewSessionId={}",
                session.candidateId(),
                session.interviewSessionId()
        );

        // Questions already exist. Do not invoke AI again.
        return finalizeStart(session, questionsDocument);
    }

    private InterviewStartResponseDto buildResponse(
            InterviewSession session,
            InterviewQuestionsDocument questionsDocument
    ) {

        validateQuestionsDocument(session, questionsDocument);

        if (!Objects.equals(
                session.totalQuestions(),
                questionsDocument.getQuestions().size()
        )) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Interview question count mismatch"
            );
        }

        return new InterviewStartResponseDto(

                interviewSessionMapper.toResponseDto(session),

                interviewQuestionsMapper.toResponseDto(
                        questionsDocument.getQuestions().getFirst()
                )
        );
    }

    private InterviewSession requireSession(
            String candidateId,
            String interviewSessionId
    ) {

        return interviewSessionRepository
                .findByInterviewSessionIdAndCandidateId(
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

    private InterviewQuestionsDocument requireQuestions(
            InterviewSession session
    ) {

        return interviewQuestionsRepository
                .findByInterviewSessionIdAndCandidateId(
                        session.interviewSessionId(),
                        session.candidateId()
                )
                .orElseThrow(
                        () -> new InterviewSessionException(
                                InterviewSessionException.Code.PERSISTENCE_FAILED,
                                "Interview questions are unavailable"
                        )
                );
    }

    private void validateQuestionsDocument(
            InterviewSession session,
            InterviewQuestionsDocument document
    ) {

        if (document == null
                || !Objects.equals(
                session.interviewSessionId(),
                document.getInterviewSessionId()
        )
                || !Objects.equals(
                session.candidateId(),
                document.getCandidateId()
        )
                || session.interviewType() != document.getInterviewType()
                || document.getQuestions() == null
                || document.getQuestions().isEmpty()) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Invalid interview questions document"
            );
        }

        var firstQuestion = document.getQuestions().getFirst();

        if (firstQuestion == null
                || firstQuestion.getQuestionId() == null
                || !firstQuestion.getQuestionId().matches("[0-9a-f]{24}")
                || !Objects.equals(firstQuestion.getSequenceNumber(), 1)) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Invalid first interview question"
            );
        }
    }

    private void validateJdReference(InterviewSession session) {

        if (session.interviewType() != InterviewType.JD_BASED) {

            return;
        }

        if (session.jdId() == null
                || !parsedJdRepository.existsByJdIdAndCandidateId(
                session.jdId(),
                session.candidateId()
        )) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.JD_NOT_FOUND,
                    "Job description not found"
            );
        }
    }

    private void requireVerifiedCvAssociation(
            InterviewSession session
    ) {
        var candidate = candidateAccess.requireCandidate();
        if (!session.candidateId().equals(candidate.id())) {
            throw new InterviewSessionException(
                    InterviewSessionException.Code.INTERVIEW_SESSION_NOT_FOUND,
                    "Interview session not found"
            );
        }
        if (!session.cvId().equals(candidate.currentCvId())) {
            throw new InterviewSessionException(
                    InterviewSessionException.Code.INVALID_SESSION_STATUS,
                    "The candidate's current CV differs from the configured CV"
            );
        }
        if (!parsedCvLookup.existsParsedCv(session.cvId())) {
            throw new InterviewSessionException(
                    InterviewSessionException.Code.CV_NOT_FOUND,
                    "Parsed CV not found"
            );
        }
    }

    private void markStartFailed(InterviewSession session) {

        try {

            int affectedRows =
                    interviewSessionRepository.markStartFailed(
                            session.interviewSessionId(),
                            session.candidateId(),
                            Instant.now()
                    );

            log.warn(
                    "Interview start failure status update completed. " +
                            "candidateId={}, interviewSessionId={}, affectedRows={}",
                    session.candidateId(),
                    session.interviewSessionId(),
                    affectedRows
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unable to update interview start failure status. " +
                            "candidateId={}, interviewSessionId={}, exceptionType={}",
                    session.candidateId(),
                    session.interviewSessionId(),
                    exception.getClass().getSimpleName()
            );
        }
    }

    private InterviewSessionException invalidSessionStatus() {

        return new InterviewSessionException(
                InterviewSessionException.Code.INVALID_SESSION_STATUS,
                "Interview cannot be started in its current status"
        );
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}
