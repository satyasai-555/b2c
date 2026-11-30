package org.welhire.b2c.interview.internal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.speech.client.AzureSpeechTokenClient;
import org.welhire.b2c.interview.internal.web.dto.SpeechTokenResponseDto;

import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewSpeechService {

    private final InterviewSessionRepository interviewSessionRepository;
    private final ObjectProvider<AzureSpeechTokenClient>
            azureSpeechTokenClientProvider;

    public SpeechTokenResponseDto generateSpeechToken(
            String candidateId,
            String interviewSessionId
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating interview Speech token generation. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        try {

            validateRequest(candidateId, interviewSessionId);

            InterviewSession session =
                    requireSession(
                            candidateId,
                            interviewSessionId
                    );

            validateSessionStatus(session);

            log.info(
                    "Interview Speech token context validated. " +
                            "candidateId={}, interviewSessionId={}, status={}",
                    candidateId,
                    interviewSessionId,
                    session.status()
            );

            AzureSpeechTokenClient client =
                    azureSpeechTokenClientProvider.getIfAvailable();

            if (client == null) {

                throw new InterviewSessionException(
                        InterviewSessionException.Code
                                .SERVICE_UNAVAILABLE,
                        "Azure Speech integration is unavailable"
                );
            }

            SpeechTokenResponseDto response =
                    client.issueToken();

            /*
             * Recheck the interview status after the external call.
             * Do not return a newly issued token if the interview
             * completed or terminated while Azure was processing.
             */
            InterviewSession currentSession =
                    requireSession(
                            candidateId,
                            interviewSessionId
                    );

            validateSessionStatus(currentSession);

            log.info(
                    "Interview Speech token generation completed successfully. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "region={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    response.region(),
                    elapsedMillis(startTime)
            );

            return response;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "Interview Speech token generation failed. " +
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
                    "Interview Speech token access denied. " +
                            "candidateId={}, interviewSessionId={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (DataAccessException exception) {

            log.error(
                    "Interview Speech token database operation failed. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "exceptionType={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Unable to validate interview session",
                    exception
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected interview Speech token failure. " +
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

    private void validateRequest(
            String candidateId,
            String interviewSessionId
    ) {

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

    private void validateSessionStatus(
            InterviewSession session
    ) {

        if (session.status() != InterviewStatus.STARTED
                && session.status() != InterviewStatus.IN_PROGRESS) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code
                            .INVALID_SESSION_STATUS,
                    "Interview is not available for speech recognition"
            );
        }
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}