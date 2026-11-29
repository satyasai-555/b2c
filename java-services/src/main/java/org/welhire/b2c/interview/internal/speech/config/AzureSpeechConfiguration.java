package org.welhire.b2c.interview.internal.speech.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io
        .PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition
        .ConditionalOnProperty;
import org.springframework.boot.context.properties
        .EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client
        .HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.welhire.b2c.interview.internal.speech.client
        .AzureSpeechTokenClient;

import java.net.URI;

@Slf4j
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "integrations.azure.speech",
        name = "enabled",
        havingValue = "true"
)
@EnableConfigurationProperties(AzureSpeechProperties.class)
public class AzureSpeechConfiguration {

    @Bean(destroyMethod = "close")
    public CloseableHttpClient azureSpeechHttpClient() {

        ConnectionConfig connectionConfig =
                ConnectionConfig.custom()
                        .setConnectTimeout(
                                Timeout.ofSeconds(5)
                        )
                        .setSocketTimeout(
                                Timeout.ofSeconds(10)
                        )
                        .build();

        var connectionManager =
                PoolingHttpClientConnectionManagerBuilder.create()
                        .setDefaultConnectionConfig(
                                connectionConfig
                        )
                        .setMaxConnTotal(30)
                        .setMaxConnPerRoute(20)
                        .build();

        RequestConfig requestConfig =
                RequestConfig.custom()
                        .setConnectionRequestTimeout(
                                Timeout.ofSeconds(5)
                        )
                        .setResponseTimeout(
                                Timeout.ofSeconds(10)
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
    public AzureSpeechTokenClient azureSpeechTokenClient(

            AzureSpeechProperties properties,

            @Qualifier("azureSpeechHttpClient")
            CloseableHttpClient httpClient
    ) {

        URI tokenEndpoint = URI.create(
                "https://" +
                        properties.getRegion() +
                        ".api.cognitive.microsoft.com" +
                        "/sts/v1.0/issueToken"
        );

        RestClient restClient = RestClient.builder()
                .requestFactory(
                        new HttpComponentsClientHttpRequestFactory(
                                httpClient
                        )
                )
                .build();

        log.info(
                "Azure Speech integration configured. region={}",
                properties.getRegion()
        );

        return new AzureSpeechTokenClient(

                restClient,

                tokenEndpoint,

                properties.getSubscriptionKey(),

                properties.getRegion()
        );
    }
}