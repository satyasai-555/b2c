package org.welhire.b2c.interview.internal.ai.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.welhire.b2c.interview.exceptions.JdParsingException;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingRequest;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingResponse;
import org.welhire.b2c.shared.ai.AiServiceError;

import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Slf4j
public class JdParsingClient {

    private static final int MAX_TEXT_LENGTH = 20_000;

    private final JdParsingApi jdParsingApi;
    private final URI endpoint;

    public JdParsingClient(
            JdParsingApi jdParsingApi,
            URI endpoint
    ) {

        this.jdParsingApi = Objects.requireNonNull(
                jdParsingApi,
                "JD parsing API must not be null"
        );

        this.endpoint = Objects.requireNonNull(
                endpoint,
                "JD parsing endpoint must not be null"
        );

        log.info("JD parsing client initialized successfully");
    }

    public JdParsingResponse parseText(
            JdParsingRequest request
    ) {

        log.debug("Received text-based JD parsing request");

        return executeParsing(
                "TEXT",
                () -> {
                    validateTextRequest(request);

                    return jdParsingApi.parseText(
                            endpoint,
                            request
                    );
                }
        );
    }

    public JdParsingResponse parseFile(
            Resource file
    ) {

        log.debug("Received file-based JD parsing request");

        return executeParsing(
                "FILE",
                () -> {
                    validateFileRequest(file);

                    return jdParsingApi.parseFile(
                            endpoint,
                            file
                    );
                }
        );
    }

    private JdParsingResponse executeParsing(
            String inputType,
            Supplier<JdParsingResponse> operation
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating JD parsing. inputType={}",
                inputType
        );

        try {

            log.debug(
                    "Preparing JD parsing operation. inputType={}",
                    inputType
            );

            JdParsingResponse response = operation.get();

            log.debug(
                    "JD parsing AI response received. inputType={}",
                    inputType
            );

            validateResponse(response);

            log.info(
                    "JD parsing completed successfully. " +
                            "inputType={}, suggestedSkillsCount={}, " +
                            "alsoConsiderCount={}, durationMs={}",
                    inputType,
                    response.suggestedSkills().size(),
                    response.alsoConsider().size(),
                    elapsedMillis(startTime)
            );

            return response;

        } catch (JdParsingException exception) {

            log.warn(
                    "JD parsing rejected. inputType={}, " +
                            "errorCode={}, durationMs={}",
                    inputType,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (ResourceAccessException exception) {

            log.error(
                    "JD parsing AI connection failed. " +
                            "inputType={}, exceptionType={}, durationMs={}",
                    inputType,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new JdParsingException(
                    JdParsingException.Code.CONNECTION_FAILED,
                    "Unable to connect to JD parsing service",
                    exception
            );

        } catch (RestClientResponseException exception) {
            AiServiceError aiError = AiServiceError.from(exception);
            if (aiError != null) {
                throw aiError;
            }

            log.error(
                    "JD parsing AI service returned HTTP error. " +
                            "inputType={}, httpStatus={}, durationMs={}",
                    inputType,
                    exception.getStatusCode().value(),
                    elapsedMillis(startTime)
            );

            throw new JdParsingException(
                    JdParsingException.Code.HTTP_ERROR,
                    "JD parsing service returned an error",
                    exception
            );

        } catch (RestClientException exception) {

            log.error(
                    "Unable to process JD parsing AI response. " +
                            "inputType={}, exceptionType={}, durationMs={}",
                    inputType,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_RESPONSE,
                    "Unable to process JD parsing service response",
                    exception
            );
        }
    }

    private void validateTextRequest(
            JdParsingRequest request
    ) {

        log.debug("Validating text-based JD parsing request");

        if (request == null
                || request.jobDescriptionText() == null
                || request.jobDescriptionText().isBlank()) {

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_REQUEST,
                    "Job description text is required"
            );
        }

        if (request.jobDescriptionText().length()
                > MAX_TEXT_LENGTH) {

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_REQUEST,
                    "Job description text must not exceed 20000 characters"
            );
        }

        log.debug(
                "Text-based JD parsing request validated. textLength={}",
                request.jobDescriptionText().length()
        );

        log.debug("Invoking text-based JD parsing AI API");
    }

    private void validateFileRequest(
            Resource file
    ) {

        log.debug("Validating file-based JD parsing request");

        if (file == null || !file.isReadable()) {

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_FILE,
                    "A readable job description file is required"
            );
        }

        String filename = file.getFilename();

        if (filename == null || filename.isBlank()) {

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_FILE,
                    "Job description file name is required"
            );
        }

        log.debug("File-based JD parsing resource validated");

        log.debug("Invoking file-based JD parsing AI API");
    }

    private void validateResponse(
            JdParsingResponse response
    ) {

        log.debug("Validating JD parsing AI response");

        if (response == null) {

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_RESPONSE,
                    "JD parsing service returned an empty response"
            );
        }

        validateSkills(
                response.suggestedSkills(),
                "suggestedSkills",
                false
        );

        validateSkills(
                response.alsoConsider(),
                "alsoConsider",
                true
        );

        log.debug("JD parsing AI response validated successfully");
    }

    private void validateSkills(
            List<String> skills,
            String fieldName,
            boolean allowEmpty
    ) {

        if (skills == null
                || (!allowEmpty && skills.isEmpty())) {

            log.warn(
                    "JD parsing response contains invalid skill collection. field={}",
                    fieldName
            );

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_RESPONSE,
                    "JD parsing response contains an invalid " + fieldName
            );
        }

        boolean containsInvalidSkills = skills.stream()
                .anyMatch(skill -> skill == null || skill.isBlank());

        if (containsInvalidSkills) {

            log.warn(
                    "JD parsing response contains invalid skill entries. field={}",
                    fieldName
            );

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_RESPONSE,
                    "JD parsing response contains invalid skill entries"
            );
        }
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}
