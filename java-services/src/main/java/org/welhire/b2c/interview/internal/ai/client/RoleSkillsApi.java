package org.welhire.b2c.interview.internal.ai.client;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.PostExchange;
import org.welhire.b2c.interview.internal.ai.dto.RoleSkillsRequest;
import org.welhire.b2c.interview.internal.ai.dto.RoleSkillsResponse;

import java.net.URI;

public interface RoleSkillsApi {

    @PostExchange(
            contentType = MediaType.APPLICATION_JSON_VALUE,
            accept = MediaType.APPLICATION_JSON_VALUE
    )
    RoleSkillsResponse recommendSkills(
            URI uri,
            @RequestBody RoleSkillsRequest request
    );
}