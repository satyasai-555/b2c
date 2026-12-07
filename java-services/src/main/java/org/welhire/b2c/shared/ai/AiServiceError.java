package org.welhire.b2c.shared.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClientResponseException;

public class AiServiceError extends RuntimeException {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final int status;

    private AiServiceError(int status, String message) {
        super(message);
        this.status = status;
    }

    public int getStatus() {
        return status;
    }

    public static AiServiceError from(RestClientResponseException response) {
        int status = response.getStatusCode().value();
        if (status != 400 && status != 413 && status != 415 && status != 422 && status != 500) {
            return null;
        }
        MediaType contentType = response.getResponseHeaders() == null
                ? null : response.getResponseHeaders().getContentType();
        if (contentType == null || !MediaType.APPLICATION_JSON.isCompatibleWith(contentType)) {
            return null;
        }
        byte[] body = response.getResponseBodyAsByteArray();
        if (body.length == 0 || body.length > 512) {
            return null;
        }
        try {
            JsonNode root = JSON.readTree(body);
            if (root == null || !root.isObject() || root.size() != 1
                    || !root.path("error").isTextual()) {
                return null;
            }
            String message = root.get("error").textValue();
            if (message.isBlank() || message.length() > 256
                    || message.chars().anyMatch(Character::isISOControl)) {
                return null;
            }
            return new AiServiceError(status, message);
        } catch (Exception ignored) {
            return null;
        }
    }
}
