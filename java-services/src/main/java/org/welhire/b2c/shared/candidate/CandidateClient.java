package org.welhire.b2c.shared.candidate;

import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.GetExchange;

public interface CandidateClient {

    @GetExchange(url = "/api/v1/candidates/me", accept = "application/json")
    CandidateResponse getAuthenticatedCandidate(
            @RequestHeader("Authorization")
            String authorization
    );
}