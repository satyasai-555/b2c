package org.welhire.b2c.interview.internal.speech.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "integrations.azure.speech")
public class AzureSpeechProperties {

    private boolean enabled;

    @NotBlank
    private String subscriptionKey;

    @NotBlank
    @Pattern(regexp = "[a-z0-9]{2,40}")
    private String region;
}