package org.welhire.b2c.interview.internal.ai.client;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.service.annotation.PostExchange;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingRequest;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingResponse;

import java.net.URI;

public interface JdParsingApi {

    @PostExchange(
            contentType = MediaType.APPLICATION_JSON_VALUE,
            accept = MediaType.APPLICATION_JSON_VALUE
    )
    JdParsingResponse parseText(
            URI uri,
            @RequestBody JdParsingRequest request
    );

    @PostExchange(
            contentType = MediaType.MULTIPART_FORM_DATA_VALUE,
            accept = MediaType.APPLICATION_JSON_VALUE
    )
    JdParsingResponse parseFile(
            URI uri,
            @RequestPart("file") Resource file
    );
}