package org.welhire.b2c.interview.internal.ai.client;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.PostExchange;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionRequest;
import org.welhire.b2c.interview.internal.ai.dto.NextQuestionResponse;

import java.net.URI;

public interface NextQuestionApi {

    @PostExchange(
            contentType = MediaType.APPLICATION_JSON_VALUE,
            accept = MediaType.APPLICATION_JSON_VALUE
    )
    NextQuestionResponse getNextQuestion(
            URI uri,
            @RequestBody
            NextQuestionRequest request
    );
}