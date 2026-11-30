package org.welhire.b2c.shared.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.modulith.NamedInterface;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;


@Slf4j
@Component
@NamedInterface("security")
public class CandidateAccess {

    private static final String CANDIDATE_AUTHORITY =
            "ROLE_CANDIDATE";

    public String requireCandidateSubject() {

        log.debug("Initiating authenticated candidate access validation");

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
                || !jwtAuthentication.isAuthenticated()) {

            log.warn("Candidate access rejected. Valid JWT authentication is required");

            throw new InsufficientAuthenticationException(
                    "Candidate authentication is required"
            );
        }

        log.debug("JWT authentication verified successfully");

        boolean hasCandidateRole =
                jwtAuthentication.getAuthorities()
                        .stream()
                        .anyMatch(authority ->
                                CANDIDATE_AUTHORITY.equals(
                                        authority.getAuthority()
                                )
                        );

        if (!hasCandidateRole) {

            log.warn("Candidate access rejected. Required candidate authority is missing");

            throw new AccessDeniedException(
                    "Candidate access is required"
            );
        }

        log.debug("Candidate authority verified successfully");

        String subject =
                jwtAuthentication.getToken().getSubject();

        if (subject == null || subject.isBlank()) {

            log.warn("Candidate access rejected. JWT subject is missing");

            throw new InsufficientAuthenticationException(
                    "Invalid candidate identity"
            );
        }

        log.debug("Authenticated candidate identity resolved successfully");

        return subject;
    }

    public String requireCandidateId() {

        requireCandidateSubject();

        // TODO: Integrate trusted internal candidate ID resolution
        // once candidate management integration is completed.

        throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Candidate identity resolution is unavailable"
        );
    }
}