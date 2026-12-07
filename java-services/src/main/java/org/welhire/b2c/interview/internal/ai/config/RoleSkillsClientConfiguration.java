package org.welhire.b2c.interview.internal.ai.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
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
import org.welhire.b2c.interview.internal.ai.client.RoleSkillsApi;
import org.welhire.b2c.interview.internal.ai.client.RoleSkillsClient;
import org.welhire.b2c.interview.internal.ai.mock.MockRoleSkillsApi;

import java.net.URI;
import java.time.Duration;

@Slf4j
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "integrations.ai.role-skills",
        name = "enabled",
        havingValue = "true"
)
public class RoleSkillsClientConfiguration {

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(
            prefix = "integrations.ai.role-skills",
            name = "mock-enabled",
            havingValue = "false",
            matchIfMissing = true
    )
    CloseableHttpClient roleSkillsHttpClient(
            @Value("${integrations.ai.role-skills.connect-timeout}")
            Duration connectTimeout,

            @Value("${integrations.ai.role-skills.read-timeout}")
            Duration readTimeout,
            @Value("${integrations.ai.internal-timeout}")
            Duration aiInternalTimeout,

            @Value("${integrations.ai.role-skills.connection-request-timeout}")
            Duration connectionRequestTimeout,

            @Value("${integrations.ai.role-skills.max-connections}")
            int maxConnections,

            @Value("${integrations.ai.role-skills.max-connections-per-route}")
            int maxConnectionsPerRoute
    ) {

        log.info("Initializing Role Skills AI HTTP client");
        if (aiInternalTimeout.isNegative() || aiInternalTimeout.isZero()
                || readTimeout.compareTo(aiInternalTimeout) <= 0) {
            throw new IllegalArgumentException("Role skills read-timeout must exceed AI internal-timeout");
        }

        log.debug(
                "Role Skills HTTP client configuration: " +
                        "connectTimeoutMs={}, readTimeoutMs={}, " +
                        "connectionRequestTimeoutMs={}, maxConnections={}, " +
                        "maxConnectionsPerRoute={}",
                connectTimeout.toMillis(),
                readTimeout.toMillis(),
                connectionRequestTimeout.toMillis(),
                maxConnections,
                maxConnectionsPerRoute
        );

        var connectionConfig = ConnectionConfig.custom()
                .setConnectTimeout(
                        Timeout.ofMilliseconds(
                                connectTimeout.toMillis()
                        )
                )
                .build();

        var connectionManager =
                PoolingHttpClientConnectionManagerBuilder.create()
                        .setDefaultConnectionConfig(connectionConfig)
                        .setMaxConnTotal(maxConnections)
                        .setMaxConnPerRoute(maxConnectionsPerRoute)
                        .build();

        var requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(
                        Timeout.ofMilliseconds(
                                connectionRequestTimeout.toMillis()
                        )
                )
                .setResponseTimeout(
                        Timeout.ofMilliseconds(
                                readTimeout.toMillis()
                        )
                )
                .build();

        log.debug(
                "Role Skills HTTP client configured with connection pooling " +
                        "and automatic retries disabled"
        );

        return HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .disableAutomaticRetries()
                .evictExpiredConnections()
                .build();
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.role-skills",
            name = "mock-enabled",
            havingValue = "false",
            matchIfMissing = true
    )
    RestClient roleSkillsRestClient(
            @Qualifier("roleSkillsHttpClient")
            CloseableHttpClient httpClient
    ) {

        log.info("Initializing Role Skills RestClient");

        var requestFactory =
                new HttpComponentsClientHttpRequestFactory(
                        httpClient
                );

        return RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.role-skills",
            name = "mock-enabled",
            havingValue = "false",
            matchIfMissing = true
    )
    RoleSkillsApi roleSkillsApi(
            @Qualifier("roleSkillsRestClient")
            RestClient restClient
    ) {

        log.info("Creating Role Skills AI HTTP service proxy");

        var proxyFactory = HttpServiceProxyFactory
                .builderFor(
                        RestClientAdapter.create(restClient)
                )
                .build();

        return proxyFactory.createClient(
                RoleSkillsApi.class
        );
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.role-skills",
            name = "mock-enabled",
            havingValue = "false",
            matchIfMissing = true
    )
    RoleSkillsClient roleSkillsClient(
            RoleSkillsApi api,

            @Value("${integrations.ai.role-skills.base-url}")
            String baseUrl,

            @Value("${integrations.ai.role-skills.path}")
            String path
    ) {

        log.info("Initializing Role Skills client in REAL mode");

        if (baseUrl.isBlank() || path.isBlank()) {

            log.error("Role Skills AI endpoint configuration is missing");

            throw new IllegalStateException(
                    "Role skills AI base URL and path are required"
            );
        }

        URI endpoint = URI.create(
                baseUrl.strip().replaceAll("/+$", "")
                        + "/"
                        + path.strip().replaceAll("^/+", "")
        );

        if (endpoint.getHost() == null
                || !("http".equalsIgnoreCase(endpoint.getScheme())
                || "https".equalsIgnoreCase(endpoint.getScheme()))) {

            log.error("Role Skills AI endpoint configuration is invalid");

            throw new IllegalStateException(
                    "Invalid role skills AI endpoint"
            );
        }

        log.info(
                "Role Skills client initialized successfully in REAL mode"
        );

        return new RoleSkillsClient(api, endpoint);
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.role-skills",
            name = "mock-enabled",
            havingValue = "true"
    )
    RoleSkillsApi mockRoleSkillsApi() {

        log.info("Initializing mock Role Skills AI API");

        return new MockRoleSkillsApi();
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.role-skills",
            name = "mock-enabled",
            havingValue = "true"
    )
    RoleSkillsClient mockRoleSkillsClient(
            RoleSkillsApi api
    ) {

        log.info("Initializing Role Skills client in MOCK mode");

        return new RoleSkillsClient(
                api,
                URI.create(
                        "https://mock.invalid/role-skills"
                )
        );
    }
}
