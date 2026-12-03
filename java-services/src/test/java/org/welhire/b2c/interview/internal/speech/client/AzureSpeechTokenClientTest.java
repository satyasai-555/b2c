package org.welhire.b2c.interview.internal.speech.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.web.dto.SpeechTokenResponseDto;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match
        .MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response
        .MockRestResponseCreators.*;

class AzureSpeechTokenClientTest {

    private static final String REGION = "centralindia";

    private static final String SUBSCRIPTION_KEY =
            "test-subscription-key";

    private static final String TOKEN =
            "test-authorization-token";

    private static final URI TOKEN_ENDPOINT = URI.create(
            "https://centralindia.api.cognitive.microsoft.com" +
                    "/sts/v1.0/issueToken"
    );

    private MockRestServiceServer mockServer;

    private AzureSpeechTokenClient azureSpeechTokenClient;

    @BeforeEach
    void setUp() {

        RestClient.Builder builder = RestClient.builder();

        mockServer =
                MockRestServiceServer.bindTo(builder).build();

        azureSpeechTokenClient =
                new AzureSpeechTokenClient(
                        builder.build(),
                        TOKEN_ENDPOINT,
                        SUBSCRIPTION_KEY,
                        REGION
                );
    }

    @Test
    void shouldGenerateSpeechAuthorizationToken() {

        mockServer.expect(requestTo(TOKEN_ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(
                        header(
                                "Ocp-Apim-Subscription-Key",
                                SUBSCRIPTION_KEY
                        )
                )
                .andExpect(
                        header(
                                "Content-Type",
                                MediaType
                                        .APPLICATION_FORM_URLENCODED_VALUE
                        )
                )
                .andExpect(content().string(""))
                .andRespond(
                        withSuccess(
                                TOKEN,
                                MediaType.TEXT_PLAIN
                        )
                );

        Instant beforeRequest = Instant.now();

        SpeechTokenResponseDto response =
                azureSpeechTokenClient.issueToken();

        Instant afterRequest = Instant.now();

        assertNotNull(response);

        assertEquals(TOKEN, response.token());

        assertEquals(REGION, response.region());

        assertFalse(
                response.expiresAt().isBefore(
                        beforeRequest.plusSeconds(600)
                )
        );

        assertFalse(
                response.expiresAt().isAfter(
                        afterRequest.plusSeconds(600)
                )
        );

        assertEquals(
                Duration.ofMinutes(1),
                Duration.between(
                        response.refreshAfter(),
                        response.expiresAt()
                )
        );

        assertFalse(
                response.toString().contains(TOKEN)
        );

        mockServer.verify();
    }

    @Test
    void shouldRejectBlankTokenResponse() {

        mockServer.expect(requestTo(TOKEN_ENDPOINT))
                .andRespond(
                        withSuccess(
                                "   ",
                                MediaType.TEXT_PLAIN
                        )
                );

        assertTokenFailure(
                InterviewSessionException.Code
                        .SPEECH_TOKEN_REQUEST_FAILED
        );

        mockServer.verify();
    }

    @Test
    void shouldRejectEmptyTokenResponse() {

        mockServer.expect(requestTo(TOKEN_ENDPOINT))
                .andRespond(withNoContent());

        assertTokenFailure(
                InterviewSessionException.Code
                        .SPEECH_TOKEN_REQUEST_FAILED
        );

        mockServer.verify();
    }

    @Test
    void shouldHandleAzureAuthenticationFailure() {

        mockServer.expect(requestTo(TOKEN_ENDPOINT))
                .andRespond(
                        withStatus(HttpStatus.UNAUTHORIZED)
                                .body("Invalid Azure credentials")
                );

        assertTokenFailure(
                InterviewSessionException.Code
                        .SPEECH_TOKEN_REQUEST_FAILED
        );

        mockServer.verify();
    }

    @Test
    void shouldHandleAzureConnectionFailure() {

        mockServer.expect(requestTo(TOKEN_ENDPOINT))
                .andRespond(request -> {

                    throw new IOException(
                            "Azure service unavailable"
                    );
                });

        assertTokenFailure(
                InterviewSessionException.Code.SERVICE_UNAVAILABLE
        );

        mockServer.verify();
    }

    @Test
    void shouldReuseCachedSpeechToken() {

        mockServer.expect(requestTo(TOKEN_ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andRespond(
                        withSuccess(
                                TOKEN,
                                MediaType.TEXT_PLAIN
                        )
                );

        SpeechTokenResponseDto firstResponse =
                azureSpeechTokenClient.issueToken();

        SpeechTokenResponseDto secondResponse =
                azureSpeechTokenClient.issueToken();

        assertSame(firstResponse, secondResponse);

        assertEquals(
                firstResponse.token(),
                secondResponse.token()
        );

        assertEquals(
                firstResponse.expiresAt(),
                secondResponse.expiresAt()
        );

        assertEquals(
                firstResponse.refreshAfter(),
                secondResponse.refreshAfter()
        );

        mockServer.verify();
    }

    private void assertTokenFailure(
            InterviewSessionException.Code expectedCode
    ) {

        InterviewSessionException exception = assertThrows(
                InterviewSessionException.class,
                azureSpeechTokenClient::issueToken
        );

        assertEquals(
                expectedCode,
                exception.getCode()
        );

        assertNull(exception.getCause());
    }
}