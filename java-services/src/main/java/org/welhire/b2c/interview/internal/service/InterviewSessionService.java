package org.welhire.b2c.interview.internal.service;

import org.bson.types.ObjectId;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.mapper.InterviewSessionMapper;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.repository.InterviewSessionRepository;
import org.welhire.b2c.interview.internal.repository.ParsedJdRepository;
import org.welhire.b2c.interview.internal.web.dto.InterviewSessionRequestDto;
import org.welhire.b2c.interview.internal.web.dto.InterviewSessionResponseDto;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewSessionService {

    private final InterviewSessionRepository interviewSessionRepository;
    private final ParsedJdRepository parsedJdRepository;
    private final InterviewSessionMapper interviewSessionMapper;
    private final Validator validator;

    public InterviewSessionResponseDto createSession(
            String candidateId,
            InterviewSessionRequestDto request
    ) {

        long startTime = System.nanoTime();

        String interviewSessionId = new ObjectId().toHexString();

        String cvId = request != null
                ? request.cvId()
                : null;

        String jdId = request != null
                ? request.jdId()
                : null;

        log.info(
                "Initiating interview session creation. " +
                        "candidateId={}, interviewSessionId={}, " +
                        "cvId={}, jdId={}",
                candidateId,
                interviewSessionId,
                cvId,
                jdId
        );

        try {

            validateCandidateId(candidateId);

            if (request == null) {

                throw invalidRequest(
                        "Interview session request is required"
                );
            }

            validateCreateRequest(request);

            List<String> selectedSkills =
                    normalizeSelectedSkills(
                            request.selectedSkills()
                    );

            log.info(
                    "Interview configuration validated. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "interviewType={}, selectedSkillsCount={}",
                    candidateId,
                    interviewSessionId,
                    request.interviewType(),
                    selectedSkills.size()
            );

            // TODO: Integrate candidate-CV ownership verification
            // once the Node.js candidate integration is available.

            if (request.interviewType() == InterviewType.JD_BASED) {

                validateJdOwnership(candidateId, request.jdId());

                log.info(
                        "Candidate JD ownership validated. " +
                                "candidateId={}, interviewSessionId={}, jdId={}",
                        candidateId,
                        interviewSessionId,
                        request.jdId()
                );
            }

            Instant now = Instant.now();

            InterviewSession session = new InterviewSession(
                    interviewSessionId,
                    candidateId,
                    request.cvId(),
                    request.jdId(),
                    request.interviewType(),
                    request.targetRole() != null
                            ? request.targetRole().strip()
                            : null,
                    request.minExperience(),
                    request.maxExperience(),
                    selectedSkills,
                    InterviewStatus.CONFIGURED,
                    null,
                    now,
                    now,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    InterviewEvaluationStatus.NOT_STARTED,
                    null
            );

            log.debug(
                    "Interview session prepared for persistence. " +
                            "candidateId={}, interviewSessionId={}, status={}",
                    candidateId,
                    interviewSessionId,
                    session.status()
            );

            int affectedRows =
                    interviewSessionRepository.insertConfigured(session);

            if (affectedRows != 1) {

                throw new InterviewSessionException(
                        InterviewSessionException.Code.PERSISTENCE_FAILED,
                        "Unable to persist interview session"
                );
            }

            log.info(
                    "Interview session persisted successfully. " +
                            "candidateId={}, interviewSessionId={}",
                    candidateId,
                    interviewSessionId
            );

            InterviewSessionResponseDto response =
                    interviewSessionMapper.toResponseDto(session);

            log.info(
                    "Interview session creation completed successfully. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "cvId={}, jdId={}, interviewType={}, " +
                            "status={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    request.cvId(),
                    request.jdId(),
                    session.interviewType(),
                    session.status(),
                    elapsedMillis(startTime)
            );

            return response;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "Interview session creation failed. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "cvId={}, jdId={}, errorCode={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    cvId,
                    jdId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (AccessDeniedException exception) {

            log.warn(
                    "Interview session creation access denied. " +
                            "candidateId={}, interviewSessionId={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (DataAccessException exception) {

            log.error(
                    "Interview session database operation failed. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "exceptionType={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Unable to persist interview session",
                    exception
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected interview session creation failure. " +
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

    public InterviewSessionResponseDto getSession(
            String candidateId,
            String interviewSessionId
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating interview session retrieval. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        try {

            validateCandidateId(candidateId);

            if (interviewSessionId == null || !interviewSessionId.matches("[0-9a-f]{24}")) {

                throw invalidRequest(
                        "Interview session ID is required"
                );
            }

            InterviewSession session =
                    interviewSessionRepository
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

            log.debug(
                    "Candidate interview session retrieved. " +
                            "candidateId={}, interviewSessionId={}, status={}",
                    candidateId,
                    interviewSessionId,
                    session.status()
            );

            InterviewSessionResponseDto response =
                    interviewSessionMapper.toResponseDto(session);

            log.info(
                    "Interview session retrieval completed successfully. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "status={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    session.status(),
                    elapsedMillis(startTime)
            );

            return response;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "Interview session retrieval failed. " +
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
                    "Interview session retrieval access denied. " +
                            "candidateId={}, interviewSessionId={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (DataAccessException exception) {

            log.error(
                    "Interview session retrieval database failure. " +
                            "candidateId={}, interviewSessionId={}, " +
                            "exceptionType={}, durationMs={}",
                    candidateId,
                    interviewSessionId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new InterviewSessionException(
                    InterviewSessionException.Code.PERSISTENCE_FAILED,
                    "Unable to retrieve interview session",
                    exception
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected interview session retrieval failure. " +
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

    private void validateCandidateId(String candidateId) {

        if (candidateId == null || !candidateId.matches("[0-9a-f]{24}")) {

            throw new AccessDeniedException(
                    "Candidate identity is required"
            );
        }
    }

    private void validateCreateRequest(
            InterviewSessionRequestDto request
    ) {

        var violations = validator.validate(request);

        if (!violations.isEmpty()) {

            log.debug(
                    "Interview session request validation failed. " +
                            "violationCount={}",
                    violations.size()
            );

            throw invalidRequest(
                    "Invalid interview session request"
            );
        }

        switch (request.interviewType()) {

            case ROLE_BASED -> validateRoleBasedContext(request);

            case JD_BASED -> validateJdBasedContext(request);
        }
    }

    private void validateRoleBasedContext(
            InterviewSessionRequestDto request
    ) {

        if (request.jdId() != null) {

            throw invalidRequest(
                    "JD ID is not applicable to role-based interviews"
            );
        }

        if (request.targetRole() == null
                || request.targetRole().isBlank()) {

            throw invalidRequest(
                    "Target role is required for role-based interviews"
            );
        }

        Integer minExperience = request.minExperience();

        Integer maxExperience = request.maxExperience();

        if (minExperience == null) {

            throw invalidRequest(
                    "Minimum experience is required"
            );
        }

        if (maxExperience != null
                && maxExperience < minExperience) {

            throw invalidRequest(
                    "Maximum experience must be greater than " +
                            "or equal to minimum experience"
            );
        }
    }

    private void validateJdBasedContext(
            InterviewSessionRequestDto request
    ) {

        if (request.jdId() == null || !request.jdId().matches("[0-9a-f]{24}")) {

            throw invalidRequest(
                    "JD ID is required for JD-based interviews"
            );
        }

        if (request.targetRole() != null
                || request.minExperience() != null
                || request.maxExperience() != null) {

            throw invalidRequest(
                    "Role-based context is not applicable " +
                            "to JD-based interviews"
            );
        }
    }

    private List<String> normalizeSelectedSkills(
            List<String> selectedSkills
    ) {

        List<String> normalizedSkills = selectedSkills.stream()
                .map(skill -> skill.strip().replaceAll("\\s+", " "))
                .toList();

        Set<String> uniqueSkills = new HashSet<>();

        for (String skill : normalizedSkills) {

            if (!uniqueSkills.add(
                    skill.toLowerCase(Locale.ROOT)
            )) {

                throw invalidRequest(
                        "Selected skills must not contain duplicates"
                );
            }
        }

        return normalizedSkills;
    }

    private void validateJdOwnership(
            String candidateId,
            String jdId
    ) {

        if (!parsedJdRepository.existsByJdIdAndCandidateId(
                jdId,
                candidateId
        )) {

            throw new InterviewSessionException(
                    InterviewSessionException.Code.JD_NOT_FOUND,
                    "Job description not found"
            );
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

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}