package org.welhire.b2c.interview.internal.ai.config;

import jakarta.validation.Validator;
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
import org.welhire.b2c.interview.internal.ai.client.InterviewAnalysisApi;
import org.welhire.b2c.interview.internal.ai.client.InterviewAnalysisClient;
import org.welhire.b2c.interview.internal.ai.mock.MockInterviewAnalysisApi;
import org.welhire.b2c.interview.internal.repository.InterviewAnswerRepository;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;

import java.net.URI;
import java.time.Duration;

@Slf4j
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "integrations.ai.interview-analysis",
        name = "enabled",
        havingValue = "true"
)
public class InterviewAnalysisClientConfiguration {

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(
            prefix = "integrations.ai.interview-analysis",
            name = "mock",
            havingValue = "false",
            matchIfMissing = true
    )
    public CloseableHttpClient interviewAnalysisHttpClient(

            @Value("${integrations.ai.interview-analysis.response-timeout:PT120S}")
            Duration responseTimeout
    ) {

        if (responseTimeout == null
                || responseTimeout.toMillis() < 1) {

            throw new IllegalArgumentException(
                    "Invalid AI interview analysis response timeout"
            );
        }

        Timeout timeout =
                Timeout.ofMilliseconds(
                        responseTimeout.toMillis()
                );

        ConnectionConfig connectionConfig =
                ConnectionConfig.custom()

                        .setConnectTimeout(
                                Timeout.ofSeconds(5)
                        )

                        .setSocketTimeout(timeout)

                        .build();

        var connectionManager =
                PoolingHttpClientConnectionManagerBuilder
                        .create()

                        .setDefaultConnectionConfig(
                                connectionConfig
                        )

                        .setMaxConnTotal(50)

                        .setMaxConnPerRoute(20)

                        .build();

        RequestConfig requestConfig =
                RequestConfig.custom()

                        .setConnectionRequestTimeout(
                                Timeout.ofSeconds(5)
                        )

                        .setResponseTimeout(timeout)

                        .build();

        return HttpClients.custom()

                .setConnectionManager(
                        connectionManager
                )

                .setDefaultRequestConfig(
                        requestConfig
                )

                .disableAutomaticRetries()

                .disableRedirectHandling()

                .build();
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.interview-analysis",
            name = "mock",
            havingValue = "false",
            matchIfMissing = true
    )
    public InterviewAnalysisApi interviewAnalysisApi(

            @Qualifier("interviewAnalysisHttpClient")
            CloseableHttpClient httpClient
    ) {

        RestClient restClient =
                RestClient.builder()

                        .requestFactory(
                                new HttpComponentsClientHttpRequestFactory(
                                        httpClient
                                )
                        )

                        .build();

        RestClientAdapter adapter =
                RestClientAdapter.create(
                        restClient
                );

        HttpServiceProxyFactory proxyFactory =
                HttpServiceProxyFactory
                        .builderFor(adapter)
                        .build();

        return proxyFactory.createClient(
                InterviewAnalysisApi.class
        );
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.interview-analysis",
            name = "mock",
            havingValue = "true"
    )
    public InterviewAnalysisApi mockInterviewAnalysisApi(

            InterviewQuestionsRepository interviewQuestionsRepository,

            InterviewAnswerRepository interviewAnswerRepository
    ) {

        log.info(
                "Mock AI interview analysis integration configured"
        );

        return new MockInterviewAnalysisApi(

                interviewQuestionsRepository,

                interviewAnswerRepository
        );
    }

    @Bean
    public InterviewAnalysisClient interviewAnalysisClient(

            InterviewAnalysisApi interviewAnalysisApi,

            Validator validator,

            @Value("${integrations.ai.interview-analysis.endpoint:}")
            String configuredEndpoint,

            @Value("${integrations.ai.interview-analysis.mock:false}")
            boolean mock
    ) {

        URI endpoint =
                mock
                        ? URI.create(
                        "https://mock.invalid/ai/v1/interview/analysis"
                )
                        : requireValidEndpoint(
                        configuredEndpoint
                );

        log.info(
                "AI interview analysis client configured. mock={}",
                mock
        );

        return new InterviewAnalysisClient(

                interviewAnalysisApi,

                endpoint,

                validator
        );
    }

    private URI requireValidEndpoint(
            String configuredEndpoint
    ) {

        if (configuredEndpoint == null
                || configuredEndpoint.isBlank()) {

            throw new IllegalArgumentException(
                    "AI interview analysis endpoint is required"
            );
        }

        URI uri;

        try {

            uri = URI.create(
                    configuredEndpoint.strip()
            );

        } catch (IllegalArgumentException exception) {

            throw new IllegalArgumentException(
                    "Invalid AI interview analysis endpoint"
            );
        }

        if (uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getFragment() != null
                || uri.getQuery() != null
                || (!"http".equalsIgnoreCase(uri.getScheme())
                && !"https".equalsIgnoreCase(uri.getScheme()))) {

            throw new IllegalArgumentException(
                    "Invalid AI interview analysis endpoint"
            );
        }

        return uri;
    }
}