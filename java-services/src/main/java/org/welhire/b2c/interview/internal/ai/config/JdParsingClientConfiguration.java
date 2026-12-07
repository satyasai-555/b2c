package org.welhire.b2c.interview.internal.ai.config;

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
import org.welhire.b2c.interview.internal.ai.client.JdParsingApi;
import org.welhire.b2c.interview.internal.ai.client.JdParsingClient;
import org.welhire.b2c.interview.internal.ai.mock.MockJdParsingApi;

import java.net.URI;

@Slf4j
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "integrations.ai.jd-parsing",
        name = "enabled",
        havingValue = "true"
)
public class JdParsingClientConfiguration {

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(
            prefix = "integrations.ai.jd-parsing",
            name = "mock-enabled",
            havingValue = "false",
            matchIfMissing = true
    )
    CloseableHttpClient jdParsingHttpClient(

            @Value("${integrations.ai.jd-parsing.connect-timeout-ms}")
            long connectTimeoutMs,

            @Value("${integrations.ai.jd-parsing.read-timeout-ms}")
            long readTimeoutMs,
            @Value("${integrations.ai.internal-timeout}")
            java.time.Duration aiInternalTimeout,

            @Value("${integrations.ai.jd-parsing.connection-request-timeout-ms}")
            long connectionRequestTimeoutMs,

            @Value("${integrations.ai.jd-parsing.max-connections}")
            int maxConnections,

            @Value("${integrations.ai.jd-parsing.max-connections-per-route}")
            int maxConnectionsPerRoute

    ) {

        log.info("Initializing JD parsing HTTP client");

        if (aiInternalTimeout.isNegative() || aiInternalTimeout.isZero()
                || readTimeoutMs <= aiInternalTimeout.toMillis()) {
            throw new IllegalArgumentException("JD parsing read-timeout must exceed AI internal-timeout");
        }

        if (connectTimeoutMs <= 0
                || readTimeoutMs <= 0
                || connectionRequestTimeoutMs <= 0
                || maxConnectionsPerRoute <= 0
                || maxConnectionsPerRoute > maxConnections) {

            throw new IllegalArgumentException(
                    "Invalid JD parsing HTTP client configuration"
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

        log.debug("JD parsing connection configuration prepared");

        PoolingHttpClientConnectionManager connectionManager =
                PoolingHttpClientConnectionManagerBuilder.create()
                        .setDefaultConnectionConfig(connectionConfig)
                        .setMaxConnTotal(maxConnections)
                        .setMaxConnPerRoute(maxConnectionsPerRoute)
                        .build();

        log.debug("JD parsing connection pool initialized");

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
                "JD parsing HTTP client initialized successfully. " +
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
            prefix = "integrations.ai.jd-parsing",
            name = "mock-enabled",
            havingValue = "false",
            matchIfMissing = true
    )
    JdParsingApi realJdParsingApi(

            @Qualifier("jdParsingHttpClient")
            CloseableHttpClient httpClient

    ) {

        log.info("Initializing real JD parsing AI API");

        HttpComponentsClientHttpRequestFactory requestFactory =
                new HttpComponentsClientHttpRequestFactory(httpClient);

        RestClient restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();

        log.debug("JD parsing RestClient initialized");

        HttpServiceProxyFactory proxyFactory =
                HttpServiceProxyFactory
                        .builderFor(
                                RestClientAdapter.create(restClient)
                        )
                        .build();

        JdParsingApi api =
                proxyFactory.createClient(JdParsingApi.class);

        log.info(
                "Real JD parsing AI API initialized successfully"
        );

        return api;
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.jd-parsing",
            name = "mock-enabled",
            havingValue = "false",
            matchIfMissing = true
    )
    JdParsingClient realJdParsingClient(

            @Qualifier("realJdParsingApi")
            JdParsingApi api,

            @Value("${integrations.ai.jd-parsing.base-url}")
            String baseUrl,

            @Value("${integrations.ai.jd-parsing.path}")
            String path

    ) {

        log.info("Initializing real JD parsing client");

        URI endpoint = buildEndpoint(baseUrl, path);

        log.debug("JD parsing endpoint validated successfully");

        JdParsingClient client =
                new JdParsingClient(api, endpoint);

        log.info(
                "Real JD parsing client initialized successfully"
        );

        return client;
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.jd-parsing",
            name = "mock-enabled",
            havingValue = "true"
    )
    JdParsingApi mockJdParsingApi() {

        log.info("Initializing mock JD parsing AI API");

        return new MockJdParsingApi();
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.jd-parsing",
            name = "mock-enabled",
            havingValue = "true"
    )
    JdParsingClient mockJdParsingClient(

            @Qualifier("mockJdParsingApi")
            JdParsingApi api

    ) {

        log.info("Initializing mock JD parsing client");

        JdParsingClient client =
                new JdParsingClient(
                        api,
                        URI.create(
                                "https://mock.invalid/jd_parsing_main/"
                        )
                );

        log.info(
                "Mock JD parsing client initialized successfully"
        );

        return client;
    }

    private URI buildEndpoint(
            String baseUrl,
            String path
    ) {

        log.debug("Validating JD parsing endpoint configuration");

        if (baseUrl == null || baseUrl.isBlank()) {

            throw new IllegalArgumentException(
                    "JD parsing base URL must be configured"
            );
        }

        if (path == null || path.isBlank()) {

            throw new IllegalArgumentException(
                    "JD parsing endpoint path must be configured"
            );
        }

        try {

            URI baseUri = URI.create(baseUrl.trim());

            if (isInValidHttpUri(baseUri)
                    || baseUri.getQuery() != null) {

                throw new IllegalArgumentException(
                        "Invalid JD parsing base URL"
                );
            }

            String normalizedBaseUrl =
                    baseUrl.trim().replaceAll("/+$", "");

            String normalizedPath =
                    "/" + path.trim().replaceFirst("^/+", "");

            URI endpoint = URI.create(
                    normalizedBaseUrl + normalizedPath
            );

            if (isInValidHttpUri(endpoint)) {

                throw new IllegalArgumentException(
                        "Invalid JD parsing endpoint"
                );
            }

            return endpoint;

        } catch (IllegalArgumentException exception) {

            log.error("Invalid JD parsing endpoint configuration");

            throw new IllegalArgumentException(
                    "JD parsing endpoint configuration is invalid"
            );
        }
    }

    private boolean isInValidHttpUri(URI uri) {

        return (!"http".equalsIgnoreCase(uri.getScheme())
                && !"https".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getFragment() != null;
    }
}
