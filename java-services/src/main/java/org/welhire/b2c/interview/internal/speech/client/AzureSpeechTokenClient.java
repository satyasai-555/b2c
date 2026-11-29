package org.welhire.b2c.interview.internal.speech.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.web.dto.SpeechTokenResponseDto;

import java.net.URI;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

@Slf4j
public class AzureSpeechTokenClient {

    private static final String SUBSCRIPTION_KEY_HEADER =
            "Ocp-Apim-Subscription-Key";
    private static final long TOKEN_VALIDITY_SECONDS = 600;
    private static final long TOKEN_REFRESH_SECONDS = 480;
    private final RestClient restClient;
    private final URI tokenEndpoint;
    private final String subscriptionKey;
    private final String region;

    public AzureSpeechTokenClient(
            RestClient restClient,
            URI tokenEndpoint,
            String subscriptionKey,
            String region
    ) {

        this.restClient = restClient;
        this.tokenEndpoint = tokenEndpoint;
        this.subscriptionKey = subscriptionKey;
        this.region = region;
    }

    public SpeechTokenResponseDto issueToken() {

        long startTime = System.nanoTime();

        Instant requestedAt = Instant.now();

        log.info(
                "Initiating Azure Speech token request. region={}",
                region
        );

        try {

            String token = restClient.post()
                    .uri(tokenEndpoint)
                    .header(
                            SUBSCRIPTION_KEY_HEADER,
                            subscriptionKey
                    )
                    .contentType(
                            MediaType.APPLICATION_FORM_URLENCODED
                    )
                    .contentLength(0)
                    .retrieve()
                    .body(String.class);

            if (token == null || token.isBlank()) {

                throw new InterviewSessionException(
                        InterviewSessionException.Code
                                .SPEECH_TOKEN_REQUEST_FAILED,
                        "Azure Speech returned an invalid token response"
                );
            }

            SpeechTokenResponseDto response =
                    new SpeechTokenResponseDto(

                            token.strip(),

                            region,

                            requestedAt.plusSeconds(
                                    TOKEN_VALIDITY_SECONDS
                            ),

                            requestedAt.plusSeconds(
                                    TOKEN_REFRESH_SECONDS
                            )
                    );

            log.info(
                    "Azure Speech token issued successfully. " +
                            "region={}, durationMs={}",
                    region,
                    elapsedMillis(startTime)
            );

            return response;

        } catch (InterviewSessionException exception) {

            log.warn(
                    "Azure Speech token request failed. " +
                            "region={}, errorCode={}, durationMs={}",
                    region,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (ResourceAccessException exception) {

            log.error(
                    "Azure Speech connection failed. " +
                            "region={}, exceptionType={}, durationMs={}",
                    region,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new InterviewSessionException(
                    InterviewSessionException.Code.SERVICE_UNAVAILABLE,
                    "Azure Speech service is unavailable"
            );

        } catch (RestClientResponseException exception) {

            log.error(
                    "Azure Speech token request rejected. " +
                            "region={}, httpStatus={}, durationMs={}",
                    region,
                    exception.getStatusCode().value(),
                    elapsedMillis(startTime)
            );

            throw new InterviewSessionException(
                    InterviewSessionException.Code
                            .SPEECH_TOKEN_REQUEST_FAILED,
                    "Unable to obtain Azure Speech authorization token"
            );

        } catch (RestClientException exception) {

            log.error(
                    "Azure Speech token response processing failed. " +
                            "region={}, exceptionType={}, durationMs={}",
                    region,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new InterviewSessionException(
                    InterviewSessionException.Code
                            .SPEECH_TOKEN_REQUEST_FAILED,
                    "Unable to process Azure Speech token response"
            );
        }
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}