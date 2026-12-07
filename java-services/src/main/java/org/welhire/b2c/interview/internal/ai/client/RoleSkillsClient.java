package org.welhire.b2c.interview.internal.ai.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.welhire.b2c.interview.exceptions.RoleSkillsException;
import org.welhire.b2c.interview.internal.ai.dto.RoleSkillsRequest;
import org.welhire.b2c.interview.internal.ai.dto.RoleSkillsResponse;
import org.welhire.b2c.shared.ai.AiServiceError;

import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

@Slf4j
public class RoleSkillsClient {

    private final RoleSkillsApi api;
    private final URI endpoint;

    public RoleSkillsClient(
            RoleSkillsApi api,
            URI endpoint
    ) {
        this.api = Objects.requireNonNull(api);
        this.endpoint = Objects.requireNonNull(endpoint);
    }

    public RoleSkillsResponse recommendSkills(
            RoleSkillsRequest request
    ) {

        long startTime = System.nanoTime();

        log.info("Role skills AI client execution initiated");

        try {

            log.debug("Validating role skills AI request");

            validateRequest(request);

            log.debug("Role skills AI request validation completed");

            log.info("Invoking downstream role skills AI API");

            RoleSkillsResponse response =
                    api.recommendSkills(endpoint, request);

            log.debug("Role skills AI API response received");

            log.debug("Validating role skills AI response");

            validateResponse(response);

            log.info(
                    "Role skills AI client execution completed successfully. " +
                            "suggestedSkillsCount={}, alsoConsiderCount={}, durationMs={}",
                    response.suggestedSkills().size(),
                    response.alsoConsider().size(),
                    elapsedMillis(startTime)
            );

            return response;

        } catch (ResourceAccessException ex) {

            log.error(
                    "Role skills AI connection failed. " +
                            "exceptionType={}, durationMs={}",
                    ex.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new RoleSkillsException(
                    RoleSkillsException.Code.CONNECTION_FAILED,
                    "Unable to connect to role skills AI service",
                    ex
            );

        } catch (RestClientResponseException ex) {
            AiServiceError aiError = AiServiceError.from(ex);
            if (aiError != null) {
                throw aiError;
            }

            log.error(
                    "Role skills AI returned HTTP error. " +
                            "downstreamStatus={}, durationMs={}",
                    ex.getStatusCode().value(),
                    elapsedMillis(startTime)
            );

            throw new RoleSkillsException(
                    RoleSkillsException.Code.HTTP_ERROR,
                    "Role skills AI service returned HTTP "
                            + ex.getStatusCode().value(),
                    ex
            );

        } catch (RestClientException ex) {

            log.error(
                    "Failed to process role skills AI response. " +
                            "exceptionType={}, durationMs={}",
                    ex.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new RoleSkillsException(
                    RoleSkillsException.Code.INVALID_RESPONSE,
                    "Unable to process role skills AI response",
                    ex
            );

        } catch (RoleSkillsException ex) {

            if (ex.getCode() == RoleSkillsException.Code.INVALID_REQUEST) {

                log.warn(
                        "Role skills AI request validation failed. " +
                                "errorCode={}, durationMs={}",
                        ex.getCode(),
                        elapsedMillis(startTime)
                );

            } else {

                log.error(
                        "Role skills AI response validation failed. " +
                                "errorCode={}, durationMs={}",
                        ex.getCode(),
                        elapsedMillis(startTime)
                );
            }

            throw ex;
        }
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }

    private void validateRequest(RoleSkillsRequest request) {

        if (request == null) {
            throw invalidRequest("Role skills request is required");
        }

        if (request.targetRole() == null) {
            throw invalidRequest("Target role must be 2-120 characters");
        }
        String normalizedRole = request.targetRole().strip().replaceAll("\\s+", " ");
        if (normalizedRole.length() < 2 || normalizedRole.length() > 120) {
            throw invalidRequest("Target role must be 2-120 characters");
        }

        if (request.minExperience() == null
                || request.minExperience() < 0) {
            throw invalidRequest(
                    "Minimum experience must be zero or greater"
            );
        }

        if (request.maxExperience() != null
                && request.maxExperience()
                < request.minExperience()) {
            throw invalidRequest(
                    "Maximum experience cannot be less than minimum experience"
            );
        }
    }

    private void validateResponse(RoleSkillsResponse response) {

        if (response == null) {
            throw invalidResponse(
                    "Role skills AI service returned an empty response"
            );
        }

        if (response.suggestedSkills() == null
                || response.suggestedSkills().isEmpty()) {
            throw invalidResponse(
                    "AI response does not contain suggested skills"
            );
        }

        validateSkills(
                response.suggestedSkills(),
                "suggestedSkills"
        );

        if (response.alsoConsider() == null) {
            throw invalidResponse(
                    "AI response does not contain alsoConsider"
            );
        }

        validateSkills(
                response.alsoConsider(),
                "alsoConsider"
        );
    }

    private void validateSkills(
            List<String> skills,
            String fieldName
    ) {
        if (skills.stream().anyMatch(
                skill -> skill == null || skill.isBlank()
        )) {
            throw invalidResponse(
                    "Invalid skill found in " + fieldName
            );
        }
    }

    private RoleSkillsException invalidRequest(String message) {
        return new RoleSkillsException(
                RoleSkillsException.Code.INVALID_REQUEST,
                message
        );
    }

    private RoleSkillsException invalidResponse(String message) {
        return new RoleSkillsException(
                RoleSkillsException.Code.INVALID_RESPONSE,
                message
        );
    }
}
