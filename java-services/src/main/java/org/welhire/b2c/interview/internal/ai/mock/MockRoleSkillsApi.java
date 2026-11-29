package org.welhire.b2c.interview.internal.ai.mock;

import lombok.extern.slf4j.Slf4j;
import org.welhire.b2c.interview.internal.ai.client.RoleSkillsApi;
import org.welhire.b2c.interview.internal.ai.dto.RoleSkillsRequest;
import org.welhire.b2c.interview.internal.ai.dto.RoleSkillsResponse;

import java.net.URI;
import java.util.List;

@Slf4j
public class MockRoleSkillsApi implements RoleSkillsApi {

    @Override
    public RoleSkillsResponse recommendSkills(
            URI uri,
            RoleSkillsRequest request
    ) {

        log.info("Mock Role Skills AI API invoked");

        log.debug("Preparing mock skill recommendations");

        RoleSkillsResponse response =
                new RoleSkillsResponse(
                        List.of(
                                "React",
                                "JavaScript",
                                "TypeScript",
                                "Web performance",
                                "Accessibility",
                                "Testing",
                                "Communication",
                                "Problem solving"
                        ),
                        List.of(
                                "Next.js",
                                "GraphQL",
                                "System design",
                                "Stakeholder management"
                        ),
                        new RoleSkillsResponse.Usage(
                                100L,
                                200L,
                                300L,
                                500L
                        )
                );

        log.info(
                "Mock Role Skills AI response generated successfully. " +
                        "suggestedSkillsCount={}, alsoConsiderCount={}",
                response.suggestedSkills().size(),
                response.alsoConsider().size()
        );

        return response;
    }
}