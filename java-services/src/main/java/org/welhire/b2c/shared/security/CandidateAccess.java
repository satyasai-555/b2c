package org.welhire.b2c.shared.security;

import lombok.extern.slf4j.Slf4j;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.welhire.b2c.shared.candidate.CandidateClient;
import org.welhire.b2c.shared.candidate.CandidateResponse;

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
    private final CandidateClient candidateClient;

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

        String email = jwtAuthentication.getToken().getClaimAsString("email");
        if (email == null || email.isBlank()) {
            throw new InsufficientAuthenticationException("Candidate email claim is required");
        }

        log.debug("Authenticated candidate identity resolved successfully");

        return subject;
    }

    public String requireCandidateId() {
        return resolveCandidate().id();
    }

    // Only the current CV can be used for a NEW interview.
    // Existing interview operations continue checking their stored candidateId.
    public String requireCandidateIdForCv(String cvId) {
        CandidateResponse.Candidate candidate = resolveCandidate();
        if (!isObjectId(cvId) || !cvId.equals(candidate.currentCvId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Candidate CV not found");
        }
        return candidate.id();
    }

    private CandidateResponse.Candidate resolveCandidate() {
        String subject = requireCandidateSubject();
        JwtAuthenticationToken authentication = (JwtAuthenticationToken)
                SecurityContextHolder.getContext().getAuthentication();
        Jwt jwt = authentication.getToken();

        String[] profiles = environment.getActiveProfiles();
        boolean localOnly = profiles.length == 1 && "local".equals(profiles[0]);
        boolean mockEnabled = environment.getProperty(
                "integrations.candidate.mock-enabled", Boolean.class, false);

        if (localOnly && mockEnabled) {
            String issuer = jwt.getClaimAsString("iss");
            if (issuer == null || issuer.isBlank()) {
                throw new InsufficientAuthenticationException("Invalid candidate issuer");
            }
            // Optional disposable local fixture. Never take the CV from the request.
            String mockCvId = environment.getProperty("integrations.candidate.mock-cv-id");
            return new CandidateResponse.Candidate(localCandidateId(issuer, subject),
                    mockCvId, null, null, null);
        }

        return resolveActualCandidate(jwt);
    }

    private CandidateResponse.Candidate resolveActualCandidate(Jwt jwt) {
        try {
            CandidateResponse response = candidateClient.getAuthenticatedCandidate(
                    "Bearer " + jwt.getTokenValue());
            if (response == null || !response.success() || response.data() == null
                    || response.data().candidate() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Invalid candidate service response");
            }
            CandidateResponse.Candidate candidate = response.data().candidate();
            if (!isObjectId(candidate.id()) || (candidate.currentCvId() != null
                    && !isObjectId(candidate.currentCvId()))) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Invalid candidate service identifiers");
            }
            return candidate;
        } catch (RestClientResponseException exception) {
            HttpStatus status = switch (exception.getStatusCode().value()) {
                case 401 -> HttpStatus.UNAUTHORIZED;
                case 403 -> HttpStatus.FORBIDDEN;
                case 404 -> HttpStatus.NOT_FOUND;
                case 429, 500, 502, 503, 504 -> HttpStatus.SERVICE_UNAVAILABLE;
                default -> HttpStatus.BAD_GATEWAY;
            };
            log.warn("Candidate service lookup failed. upstreamStatus={}",
                    exception.getStatusCode().value());
            throw new ResponseStatusException(status, "Candidate identity resolution failed");
        } catch (ResourceAccessException exception) {
            log.warn("Candidate identity service is unavailable");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Candidate identity service is unavailable");
        } catch (RestClientException exception) {
            log.warn("Candidate identity service returned an unreadable response");
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Invalid candidate service response");
        }
    }

    private static boolean isObjectId(String id) {
        return id != null && id.matches("[0-9a-f]{24}");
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
