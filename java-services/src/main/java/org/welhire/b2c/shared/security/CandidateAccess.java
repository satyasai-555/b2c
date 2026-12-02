package org.welhire.b2c.shared.security;

import lombok.extern.slf4j.Slf4j;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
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
@RequiredArgsConstructor
@NamedInterface("security")
public class CandidateAccess {

    private final Environment environment;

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
        String subject = requireCandidateSubject();

        String[] profiles = environment.getActiveProfiles();
        boolean localOnly = profiles.length == 1 && "local".equals(profiles[0]);
        boolean mockEnabled = environment.getProperty(
                "integrations.candidate.mock-enabled", Boolean.class, false);

        if (localOnly && mockEnabled) {
            JwtAuthenticationToken authentication = (JwtAuthenticationToken)
                    SecurityContextHolder.getContext().getAuthentication();
            assert authentication != null;
            String issuer = authentication.getToken().getClaimAsString("iss");
            if (issuer == null || issuer.isBlank()) {
                throw new InsufficientAuthenticationException("Invalid candidate issuer");
            }
            return localCandidateId(issuer, subject);
        }

        // Real Node identity resolution will be implemented once its contract is confirmed.
        throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Candidate identity resolution is unavailable"
        );
    }

    private static String localCandidateId(String issuer, String subject) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                    ("welhire-local-candidate:" + issuer.length() + ":" + issuer + subject)
                            .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 12);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
