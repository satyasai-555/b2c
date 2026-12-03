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
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.welhire.b2c.shared.candidate.CandidateClient;
import org.welhire.b2c.shared.candidate.CandidateResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CandidateAccessTest {

    private static final String ID =
            "674b01234567890123456789";

    private static final String CV =
            "674b01234567890123456780";

    private final MockEnvironment environment =
            new MockEnvironment();

    private final CandidateClient client =
            mock(CandidateClient.class);

    private final CandidateAccess access =
            new CandidateAccess(environment, client);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String subject, String role) {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim(
                        "iss",
                        "https://local.example/realms/welhire"
                )
                .claim("email", "candidate@example.test")
                .subject(subject)
                .build();

        SecurityContextHolder.getContext()
                .setAuthentication(
                        new JwtAuthenticationToken(
                                jwt,
                                List.of(
                                        new SimpleGrantedAuthority(role)
                                )
                        )
                );
    }

    private void actualCandidate(String id, String cv) {

        when(client.getAuthenticatedCandidate("Bearer test-token"))
                .thenReturn(
                        new CandidateResponse(
                                true,
                                new CandidateResponse.CandidateData(
                                        new CandidateResponse.Candidate(
                                                id,
                                                cv,
                                                "Java Developer",
                                                5,
                                                null
                                        )
                                )
                        )
                );
    }

    @Test
    void resolvesActualCandidateAndForwardsOriginalToken() {

        authenticate("subject-a", "ROLE_CANDIDATE");

        actualCandidate(ID, CV);

        assertEquals(ID, access.requireCandidateId());

        verify(client)
                .getAuthenticatedCandidate("Bearer test-token");
    }

    @Test
    void resolvesCandidateAndCurrentCvFromTrustedService() {

        authenticate("subject-a", "ROLE_CANDIDATE");

        actualCandidate(ID, CV);

        CandidateResponse.Candidate candidate =
                access.requireCandidate();

        assertEquals(ID, candidate.id());

        assertEquals(CV, candidate.currentCvId());

        verify(client)
                .getAuthenticatedCandidate("Bearer test-token");
    }

    @Test
    void candidateWithoutCvCanResolveIdentity() {

        authenticate("subject-a", "ROLE_CANDIDATE");

        actualCandidate(ID, null);

        CandidateResponse.Candidate candidate =
                access.requireCandidate();

        assertEquals(ID, candidate.id());

        assertNull(candidate.currentCvId());
    }

    @Test
    void rejectsMalformedCandidateResponse() {

        authenticate("subject-a", "ROLE_CANDIDATE");

        actualCandidate("invalid-id", CV);

        assertEquals(
                502,
                assertThrows(
                        ResponseStatusException.class,
                        access::requireCandidateId
                ).getStatusCode().value()
        );
    }

    @Test
    void rejectsMalformedCurrentCvId() {

        authenticate("subject-a", "ROLE_CANDIDATE");

        actualCandidate(ID, "invalid-cv-id");

        assertEquals(
                502,
                assertThrows(
                        ResponseStatusException.class,
                        access::requireCandidate
                ).getStatusCode().value()
        );
    }

    @Test
    void mapsMissingCandidateToNotFound() {

        authenticate("subject-a", "ROLE_CANDIDATE");

        when(client.getAuthenticatedCandidate("Bearer test-token"))
                .thenThrow(
                        new HttpClientErrorException(
                                HttpStatus.NOT_FOUND
                        )
                );

        assertEquals(
                404,
                assertThrows(
                        ResponseStatusException.class,
                        access::requireCandidateId
                ).getStatusCode().value()
        );
    }

    @Test
    void unavailableNodeDoesNotFallBackToMock() {

        environment.setActiveProfiles("local");

        environment.setProperty(
                "integrations.candidate.mock-enabled",
                "false"
        );

        authenticate("subject-a", "ROLE_CANDIDATE");

        when(client.getAuthenticatedCandidate("Bearer test-token"))
                .thenThrow(
                        new ResourceAccessException("timeout")
                );

        assertEquals(
                503,
                assertThrows(
                        ResponseStatusException.class,
                        access::requireCandidateId
                ).getStatusCode().value()
        );
    }

    @Test
    void mockModeIsLocalOnlyAndStable() {

        environment.setActiveProfiles("local");

        environment.setProperty(
                "integrations.candidate.mock-enabled",
                "true"
        );

        environment.setProperty(
                "integrations.candidate.mock-cv-id",
                CV
        );

        authenticate("subject-a", "ROLE_CANDIDATE");

        CandidateResponse.Candidate candidate =
                access.requireCandidate();

        String mockId = candidate.id();

        assertTrue(mockId.matches("[0-9a-f]{24}"));

        assertEquals(CV, candidate.currentCvId());

        assertEquals(mockId, access.requireCandidateId());

        authenticate("subject-b", "ROLE_CANDIDATE");

        assertNotEquals(
                mockId,
                access.requireCandidateId()
        );

        verifyNoInteractions(client);

        environment.setActiveProfiles("local", "prod");

        actualCandidate(ID, CV);

        assertEquals(ID, access.requireCandidateId());
    }

    @Test
    void rejectsUnauthenticatedRequestBeforeNodeCall() {

        assertThrows(
                InsufficientAuthenticationException.class,
                access::requireCandidateId
        );

        verifyNoInteractions(client);
    }

    @Test
    void rejectsNonCandidateBeforeNodeCall() {

        authenticate("subject-a", "ROLE_ADMIN");

        assertThrows(
                AccessDeniedException.class,
                access::requireCandidateId
        );

        verifyNoInteractions(client);
    }
}