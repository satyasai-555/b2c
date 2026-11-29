package org.welhire.b2c.shared.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.BearerTokenError;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class JwtAuthenticationEntryPoint
        implements AuthenticationEntryPoint {

    private final BearerTokenAuthenticationEntryPoint delegate =
            new BearerTokenAuthenticationEntryPoint();

    @Override
    public void commence(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull AuthenticationException authException
    ) throws IOException {

        log.warn(
                "JWT authentication failed. method={}, path={}, exceptionType={}",
                request.getMethod(),
                request.getRequestURI(),
                authException.getClass().getSimpleName()
        );

        if (response.isCommitted()) {
            log.debug(
                    "Skipping authentication error response because response is committed"
            );
            return;
        }

        log.debug("Preparing bearer token authentication error response");

        delegate.commence(
                request,
                response,
                sanitizeException(authException)
        );

        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        if (response.getStatus() == HttpServletResponse.SC_BAD_REQUEST) {

            response.getWriter().write("""
                    {
                        "code": "INVALID_AUTHENTICATION_REQUEST",
                        "message": "Invalid authentication request"
                    }
                    """);

        } else {

            response.getWriter().write("""
                    {
                        "code": "UNAUTHORIZED",
                        "message": "A valid access token is required"
                    }
                    """);
        }

        log.debug(
                "Authentication error response generated. httpStatus={}",
                response.getStatus()
        );
    }

    private AuthenticationException sanitizeException(
            AuthenticationException exception
    ) {

        if (exception instanceof OAuth2AuthenticationException oauthException
                && oauthException.getError() instanceof BearerTokenError error) {

            return new OAuth2AuthenticationException(
                    new BearerTokenError(
                            error.getErrorCode(),
                            error.getHttpStatus(),
                            null,
                            null
                    )
            );
        }

        return exception;
    }
}