package org.welhire.b2c.interview.internal.ai.client;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.PostExchange;
import org.welhire.b2c.interview.internal.ai.dto.JdBasedQuestionGenerationRequest;
import org.welhire.b2c.interview.internal.ai.dto.QuestionGenerationResponse;
import org.welhire.b2c.interview.internal.ai.dto.RoleBasedQuestionGenerationRequest;

import java.net.URI;

public interface QuestionGenerationApi {

    @PostExchange(
            contentType = MediaType.APPLICATION_JSON_VALUE,
            accept = MediaType.APPLICATION_JSON_VALUE
    )
    QuestionGenerationResponse generateRoleBased(
            URI uri,
            @RequestBody RoleBasedQuestionGenerationRequest request
    );

    @PostExchange(
            contentType = MediaType.APPLICATION_JSON_VALUE,
            accept = MediaType.APPLICATION_JSON_VALUE
    )
    QuestionGenerationResponse generateJdBased(
            URI uri,
            @RequestBody JdBasedQuestionGenerationRequest request
    );
}