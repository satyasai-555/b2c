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
import org.welhire.b2c.interview.internal.ai.mock.MockNextQuestionApi;
import org.welhire.b2c.interview.internal.ai.client.NextQuestionApi;
import org.welhire.b2c.interview.internal.ai.client.NextQuestionClient;
import org.welhire.b2c.interview.internal.repository.InterviewAnswerRepository;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;

import java.net.URI;

@Slf4j
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "integrations.ai.next-question",
        name = "enabled",
        havingValue = "true"
)
public class NextQuestionClientConfiguration {

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(
            prefix = "integrations.ai.next-question",
            name = "mock",
            havingValue = "false",
            matchIfMissing = true
    )
    public CloseableHttpClient nextQuestionHttpClient() {

        ConnectionConfig connectionConfig =
                ConnectionConfig.custom()
                        .setConnectTimeout(
                                Timeout.ofSeconds(5)
                        )
                        .setSocketTimeout(
                                Timeout.ofSeconds(120)
                        )
                        .build();

        var connectionManager =
                PoolingHttpClientConnectionManagerBuilder.create()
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
                        .setResponseTimeout(
                                Timeout.ofSeconds(120)
                        )
                        .build();

        return HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .disableAutomaticRetries()
                .disableRedirectHandling()
                .build();
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.next-question",
            name = "mock",
            havingValue = "false",
            matchIfMissing = true
    )
    public NextQuestionApi nextQuestionApi(

            @Qualifier("nextQuestionHttpClient")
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
                RestClientAdapter.create(restClient);

        HttpServiceProxyFactory proxyFactory =
                HttpServiceProxyFactory
                        .builderFor(adapter)
                        .build();

        return proxyFactory.createClient(
                NextQuestionApi.class
        );
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "integrations.ai.next-question",
            name = "mock",
            havingValue = "true"
    )
    public NextQuestionApi mockNextQuestionApi(

            InterviewQuestionsRepository interviewQuestionsRepository,

            InterviewAnswerRepository interviewAnswerRepository
    ) {

        log.info(
                "Mock AI next question integration configured"
        );

        return new MockNextQuestionApi(

                interviewQuestionsRepository,

                interviewAnswerRepository
        );
    }

    @Bean
    public NextQuestionClient nextQuestionClient(
            NextQuestionApi nextQuestionApi,
            Validator validator,
            @Value("${integrations.ai.next-question.endpoint:}")
            String configuredEndpoint,
            @Value("${integrations.ai.next-question.mock:false}")
            boolean mock
    ) {

        URI endpoint =
                mock
                        ? URI.create(
                        "https://mock.invalid/next-question/"
                )
                        : requireValidEndpoint(
                        configuredEndpoint
                );

        log.info(
                "AI next question client configured. mock={}",
                mock
        );

        return new NextQuestionClient(
                nextQuestionApi,
                endpoint,
                validator
        );
    }

    private URI requireValidEndpoint(String endpoint) {

        if (endpoint == null || endpoint.isBlank()) {

            throw new IllegalArgumentException(
                    "AI next question endpoint is required"
            );
        }

        URI uri;

        try {

            uri = URI.create(endpoint.strip());

        } catch (IllegalArgumentException exception) {

            throw new IllegalArgumentException(
                    "Invalid AI next question endpoint"
            );
        }

        if (uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getFragment() != null
                || uri.getQuery() != null
                || (!"http".equalsIgnoreCase(uri.getScheme())
                && !"https".equalsIgnoreCase(uri.getScheme()))) {

            throw new IllegalArgumentException(
                    "Invalid AI next question endpoint"
            );
        }

        return uri;
    }
}