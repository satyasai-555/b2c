package org.welhire.b2c.interview.internal.ai.config;

import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import org.welhire.b2c.interview.internal.ai.client.QuestionGenerationApi;
import org.welhire.b2c.interview.internal.ai.client.QuestionGenerationClient;
import org.welhire.b2c.interview.internal.ai.mock.MockQuestionGenerationApi;

import java.net.URI;

@Slf4j
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "integrations.ai.question-generation",
        name = "enabled",
        havingValue = "true"
)
public class QuestionGenerationClientConfiguration {

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(
            prefix = "integrations.ai.question-generation",
            name = "mock-enabled",
            havingValue = "false",
            matchIfMissing = true
    )
    CloseableHttpClient questionGenerationHttpClient(

            @Value("${integrations.ai.question-generation.connect-timeout-ms}")
            long connectTimeoutMs,

            @Value("${integrations.ai.question-generation.read-timeout-ms}")
            long readTimeoutMs,

            @Value("${integrations.ai.question-generation.connection-request-timeout-ms}")
            long connectionRequestTimeoutMs,

            @Value("${integrations.ai.question-generation.max-connections}")
            int maxConnections,

            @Value("${integrations.ai.question-generation.max-connections-per-route}")
            int maxConnectionsPerRoute

    ) {

        log.info("Initializing question generation HTTP client");

        if (connectTimeoutMs <= 0
                || readTimeoutMs <= 0
                || connectionRequestTimeoutMs <= 0
                || maxConnectionsPerRoute <= 0
                || maxConnectionsPerRoute > maxConnections) {

            throw new IllegalArgumentException(
                    "Invalid question generation HTTP client configuration"
            );
        }

        ConnectionConfig connectionConfig =
                ConnectionConfig.custom()
                        .setConnectTimeout(
                                Timeout.ofMilliseconds(connectTimeoutMs)
                        )
                        .setSocketTimeout(
                                Timeout.ofMilliseconds(readTimeoutMs)
                        )
                        .build();

        log.debug(
                "Question generation connection configuration prepared"
        );

        PoolingHttpClientConnectionManager connectionManager =
                PoolingHttpClientConnectionManagerBuilder.create()
                        .setDefaultConnectionConfig(connectionConfig)
                        .setMaxConnTotal(maxConnections)
                        .setMaxConnPerRoute(maxConnectionsPerRoute)
                        .build();

        log.debug("Question generation connection pool initialized");

        RequestConfig requestConfig =
                RequestConfig.custom()
                        .setResponseTimeout(
                                Timeout.ofMilliseconds(readTimeoutMs)
                        )
                        .setConnectionRequestTimeout(
                                Timeout.ofMilliseconds(
                                        connectionRequestTimeoutMs
                                )
                        )
                        .build();

        CloseableHttpClient httpClient =
                HttpClients.custom()
                        .setConnectionManager(connectionManager)
                        .setDefaultRequestConfig(requestConfig)
                        .disableAutomaticRetries()
                        .disableRedirectHandling()
                        .evictExpiredConnections()
                        .build();

        log.info(
                "Question generation HTTP client initialized successfully. " +
                        "connectTimeoutMs={}, readTimeoutMs={}, " +
                        "connectionRequestTimeoutMs={}, " +
                        "maxConnections={}, maxConnectionsPerRoute={}, " +
                        "automaticRetriesEnabled=false",
                connectTimeoutMs,
                readTimeoutMs,
                connectionRequestTimeoutMs,
                maxConnections,
                maxConnectionsPerRoute
        );

        return httpClient;
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.question-generation",
            name = "mock-enabled",
            havingValue = "false",
            matchIfMissing = true
    )
    QuestionGenerationApi questionGenerationApi(

            @Qualifier("questionGenerationHttpClient")
            CloseableHttpClient httpClient

    ) {

        log.info("Initializing question generation AI API");

        HttpComponentsClientHttpRequestFactory requestFactory =
                new HttpComponentsClientHttpRequestFactory(httpClient);

        RestClient restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();

        log.debug("Question generation RestClient initialized");

        HttpServiceProxyFactory proxyFactory =
                HttpServiceProxyFactory
                        .builderFor(
                                RestClientAdapter.create(restClient)
                        )
                        .build();

        QuestionGenerationApi api =
                proxyFactory.createClient(
                        QuestionGenerationApi.class
                );

        log.info(
                "Question generation AI API initialized successfully"
        );

        return api;
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.question-generation",
            name = "mock-enabled",
            havingValue = "false",
            matchIfMissing = true
    )
    QuestionGenerationClient questionGenerationClient(

            @Qualifier("questionGenerationApi")
            QuestionGenerationApi api,

            @Value("${integrations.ai.question-generation.base-url}")
            String baseUrl,

            @Value("${integrations.ai.question-generation.role-based-path}")
            String roleBasedPath,

            @Value("${integrations.ai.question-generation.jd-based-path}")
            String jdBasedPath,

            Validator validator

    ) {

        log.info("Initializing question generation client");

        URI roleBasedEndpoint =
                buildEndpoint(baseUrl, roleBasedPath);

        log.debug(
                "Role-based question generation endpoint validated"
        );

        URI jdBasedEndpoint =
                buildEndpoint(baseUrl, jdBasedPath);

        log.debug(
                "JD-based question generation endpoint validated"
        );

        QuestionGenerationClient client =
                new QuestionGenerationClient(
                        api,
                        roleBasedEndpoint,
                        jdBasedEndpoint,
                        validator
                );

        log.info(
                "Question generation client initialized successfully"
        );

        return client;
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.question-generation",
            name = "mock-enabled",
            havingValue = "true"
    )
    QuestionGenerationApi mockQuestionGenerationApi() {

        log.info("Initializing mock question generation AI API");

        return new MockQuestionGenerationApi();
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.question-generation",
            name = "mock-enabled",
            havingValue = "true"
    )
    QuestionGenerationClient mockQuestionGenerationClient(

            @Qualifier("mockQuestionGenerationApi")
            QuestionGenerationApi api,

            Validator validator

    ) {

        log.info("Initializing mock question generation client");

        QuestionGenerationClient client =
                new QuestionGenerationClient(
                        api,
                        URI.create(
                                "https://mock.invalid/role-based/"
                        ),
                        URI.create(
                                "https://mock.invalid/jd-based/"
                        ),
                        validator
                );

        log.info(
                "Mock question generation client initialized successfully"
        );

        return client;
    }

    private URI buildEndpoint(
            String baseUrl,
            String path
    ) {

        if (baseUrl == null || baseUrl.isBlank()) {

            throw new IllegalArgumentException(
                    "Question generation base URL must be configured"
            );
        }

        if (path == null || path.isBlank()) {

            throw new IllegalArgumentException(
                    "Question generation endpoint path must be configured"
            );
        }

        try {

            URI baseUri = URI.create(baseUrl.trim());

            if (isInvalidHttpUri(baseUri)) {

                throw new IllegalArgumentException(
                        "Invalid question generation base URL"
                );
            }

            URI pathUri = URI.create(path.trim());

            if (pathUri.isAbsolute()
                    || pathUri.getRawAuthority() != null
                    || pathUri.getRawQuery() != null
                    || pathUri.getRawFragment() != null) {

                throw new IllegalArgumentException(
                        "Invalid question generation endpoint path"
                );
            }

            String normalizedBaseUrl =
                    baseUrl.trim().replaceAll("/+$", "");

            String normalizedPath =
                    "/" + path.trim().replaceFirst("^/+", "");

            URI endpoint = URI.create(
                    normalizedBaseUrl + normalizedPath
            );

            if (isInvalidHttpUri(endpoint)) {

                throw new IllegalArgumentException(
                        "Invalid question generation endpoint"
                );
            }

            return endpoint;

        } catch (IllegalArgumentException exception) {

            log.error(
                    "Invalid question generation endpoint configuration"
            );

            throw new IllegalArgumentException(
                    "Question generation endpoint configuration is invalid"
            );
        }
    }

    private boolean isInvalidHttpUri(URI uri) {

        return (!"http".equalsIgnoreCase(uri.getScheme())
                && !"https".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getQuery() != null
                || uri.getFragment() != null;
    }
}