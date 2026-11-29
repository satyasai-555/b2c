package org.welhire.b2c.interview.internal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.welhire.b2c.interview.exceptions.RoleSkillsException;
import org.welhire.b2c.interview.internal.ai.client.RoleSkillsClient;
import org.welhire.b2c.interview.internal.ai.dto.RoleSkillsRequest;
import org.welhire.b2c.interview.internal.ai.dto.RoleSkillsResponse;
import org.welhire.b2c.interview.internal.web.dto.RoleSkillsResponseDto;

import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class RoleSkillsService {

    private final ObjectProvider<RoleSkillsClient> roleSkillsClientProvider;

    public RoleSkillsResponseDto recommendSkills(
            RoleSkillsRequest request
    ) {

        long startTime = System.nanoTime();

        log.info("Role skills recommendation flow initiated");

        try {

            log.debug("Checking availability of RoleSkillsClient");

            RoleSkillsClient client =
                    roleSkillsClientProvider.getIfAvailable();

            if (client == null) {
                throw new RoleSkillsException(
                        RoleSkillsException.Code.SERVICE_UNAVAILABLE,
                        "Role skills recommendation service is unavailable"
                );
            }

            log.debug("RoleSkillsClient is available");

            log.info("Initiating downstream AI role skills recommendation");

            RoleSkillsResponse response =
                    client.recommendSkills(request);

            log.info(
                    "Role skills AI response received successfully. " +
                            "suggestedSkillsCount={}, alsoConsiderCount={}",
                    response.suggestedSkills().size(),
                    response.alsoConsider().size()
            );

            log.debug("Mapping AI response to frontend response DTO");

            RoleSkillsResponse.Usage usage = response.usage();

            RoleSkillsResponseDto responseDto =
                    new RoleSkillsResponseDto(
                            response.suggestedSkills(),
                            response.alsoConsider(),
                            usage == null
                                    ? null
                                    : new RoleSkillsResponseDto.Usage(
                                    usage.embeddingTokens(),
                                    usage.llmPromptTokens(),
                                    usage.llmCompletionTokens(),
                                    usage.totalLlmTokenCount()
                            )
                    );

            log.info(
                    "Role skills recommendation completed successfully. " +
                            "durationMs={}",
                    elapsedMillis(startTime)
            );

            return responseDto;

        } catch (RoleSkillsException ex) {

            switch (ex.getCode()) {

                case INVALID_REQUEST, SERVICE_UNAVAILABLE ->
                        log.warn(
                                "Role skills recommendation rejected. " +
                                        "errorCode={}, durationMs={}",
                                ex.getCode(),
                                elapsedMillis(startTime)
                        );

                default -> log.error(
                        "Role skills recommendation failed. " +
                                "errorCode={}, durationMs={}",
                        ex.getCode(),
                        elapsedMillis(startTime)
                );
            }

            throw ex;

        } catch (RuntimeException ex) {

            log.error(
                    "Unexpected failure during role skills recommendation. " +
                            "exceptionType={}, durationMs={}",
                    ex.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw ex;
        }
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}