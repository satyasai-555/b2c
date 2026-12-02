package org.welhire.b2c.shared.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CandidateAccessTest {
    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("integrations.candidate.mock-enabled", "true");
    private final CandidateAccess access = new CandidateAccess(environment);

    @AfterEach
    void clearContext() { SecurityContextHolder.clearContext(); }

    private void authenticate(String subject, String role) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "RS256")
                .claim("iss", "https://local.example/realms/welhire")
                .subject(subject).build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(role))));
    }

    @Test
    void localIdentityIsStableAndCandidateSpecific() {
        environment.setActiveProfiles("local");
        authenticate("candidate-a", "ROLE_CANDIDATE");
        String id = access.requireCandidateId();
        assertTrue(id.matches("[0-9a-f]{24}"));
        assertEquals(id, access.requireCandidateId());
        authenticate("candidate-b", "ROLE_CANDIDATE");
        assertNotEquals(id, access.requireCandidateId());
    }

    @Test
    void rejectsUnauthenticatedAccess() {
        environment.setActiveProfiles("local");
        assertThrows(InsufficientAuthenticationException.class, access::requireCandidateId);
    }

    @Test
    void rejectsNonCandidateRole() {
        environment.setActiveProfiles("local");
        authenticate("candidate-a", "ROLE_ADMIN");
        assertThrows(AccessDeniedException.class, access::requireCandidateId);
    }

    @Test
    void rejectsMockOutsideLocalProfile() {
        authenticate("candidate-a", "ROLE_CANDIDATE");
        environment.setActiveProfiles("prod");
        assertEquals(503, assertThrows(ResponseStatusException.class,
                access::requireCandidateId).getStatusCode().value());
        environment.setActiveProfiles("local", "prod");
        assertEquals(503, assertThrows(ResponseStatusException.class,
                access::requireCandidateId).getStatusCode().value());
    }

    @Test
    void rejectsMockWhenDisabled() {
        environment.setActiveProfiles("local");
        environment.setProperty("integrations.candidate.mock-enabled", "false");
        authenticate("candidate-a", "ROLE_CANDIDATE");
        assertEquals(503, assertThrows(ResponseStatusException.class,
                access::requireCandidateId).getStatusCode().value());
    }
}
