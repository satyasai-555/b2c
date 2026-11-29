package org.welhire.b2c.interview.internal.ai.client;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.PostExchange;
import org.welhire.b2c.interview.internal.ai.dto.InterviewAnalysisResponse;
import org.welhire.b2c.interview.internal.ai.dto.JdBasedInterviewAnalysisRequest;
import org.welhire.b2c.interview.internal.ai.dto.RoleBasedInterviewAnalysisRequest;

import java.net.URI;

public interface InterviewAnalysisApi {

    @PostExchange(
            contentType = MediaType.APPLICATION_JSON_VALUE,
            accept = MediaType.APPLICATION_JSON_VALUE
    )
    InterviewAnalysisResponse analyzeRoleBased(

            URI uri,

            @RequestBody
            RoleBasedInterviewAnalysisRequest request
    );

    @PostExchange(
            contentType = MediaType.APPLICATION_JSON_VALUE,
            accept = MediaType.APPLICATION_JSON_VALUE
    )
    InterviewAnalysisResponse analyzeJdBased(

            URI uri,

            @RequestBody
            JdBasedInterviewAnalysisRequest request
    );
}