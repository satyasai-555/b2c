package org.welhire.b2c.shared.ai;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class AiServiceErrorTest {
    @Test
    void preservesDocumentedStatusAndSafeBody() {
        AiServiceError error = AiServiceError.from(response(422,
                "{\"error\":\"No readable text found in the file.\"}"));

        assertThat(error).isNotNull();
        assertThat(error.getStatus()).isEqualTo(422);
        assertThat(error.getMessage()).isEqualTo("No readable text found in the file.");
    }

    @Test
    void rejectsUnexpectedShapeAndStatus() {
        assertThat(AiServiceError.from(response(422,
                "{\"error\":\"bad\",\"details\":\"private\"}"))).isNull();
        assertThat(AiServiceError.from(response(502,
                "{\"error\":\"bad gateway\"}"))).isNull();
    }

    private RestClientResponseException response(int status, String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new RestClientResponseException("AI error", status, "", headers,
                body.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
    }
}
