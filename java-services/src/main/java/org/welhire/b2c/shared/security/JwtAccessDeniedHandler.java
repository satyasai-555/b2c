package org.welhire.b2c.shared.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class JwtAccessDeniedHandler
        implements AccessDeniedHandler {

    private final BearerTokenAccessDeniedHandler delegate =
            new BearerTokenAccessDeniedHandler();

    @Override
    public void handle(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull AccessDeniedException accessDeniedException
    ) throws IOException {

        log.warn(
                "Authenticated API access denied. method={}, path={}, exceptionType={}",
                request.getMethod(),
                request.getRequestURI(),
                accessDeniedException.getClass().getSimpleName()
        );

        if (response.isCommitted()) {
            log.debug(
                    "Skipping access denied response because response is committed"
            );
            return;
        }

        log.debug("Preparing authorization failure response");

        delegate.handle(
                request,
                response,
                accessDeniedException
        );

        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        response.getWriter().write("""
                {
                    "code": "ACCESS_DENIED",
                    "message": "You do not have permission to access this resource"
                }
                """);

        log.debug(
                "Authorization failure response generated. httpStatus={}",
                response.getStatus()
        );
    }
}