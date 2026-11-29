package org.welhire.b2c.interview.internal.ai.mock;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.welhire.b2c.interview.internal.ai.client.JdParsingApi;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingRequest;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingResponse;

import java.net.URI;
import java.util.List;

@Slf4j
public class MockJdParsingApi implements JdParsingApi {

    @Override
    public JdParsingResponse parseText(
            URI uri,
            JdParsingRequest request
    ) {

        log.info("Mock JD parsing API invoked. inputType=TEXT");

        return buildMockResponse();
    }

    @Override
    public JdParsingResponse parseFile(
            URI uri,
            Resource file
    ) {

        log.info("Mock JD parsing API invoked. inputType=FILE");

        return buildMockResponse();
    }

    private JdParsingResponse buildMockResponse() {

        log.debug("Preparing mock JD parsing response");

        JdParsingResponse response = new JdParsingResponse(

                // Job title
                "Senior Frontend Engineer",

                // Job designation
                "Frontend Engineer",

                // Department
                "Engineering",

                // Years of experience
                "4+",

                // Hard skills
                List.of(
                        "React",
                        "TypeScript",
                        "Next.js",
                        "Testing",
                        "Web performance"
                ),

                // Soft skills
                List.of(
                        "Collaboration",
                        "Communication"
                ),

                // Good-to-have skills
                List.of(
                        "GraphQL",
                        "System design"
                ),

                // Responsibilities
                List.of(
                        "Build modern, high-performance web applications",
                        "Collaborate with product managers and UX designers"
                ),

                // Education qualification
                null,

                // Behavioral competencies
                List.of(
                        "Ownership",
                        "Problem solving"
                ),

                // Preferred qualifications
                null,

                // Work location
                "Bengaluru",

                // Contract type
                null,

                // Work mode
                "Hybrid",

                // Work mode description
                null,

                // Company name
                "Kairo Health",

                // About company
                "Kairo Health",

                // About business
                "Healthcare technology",

                // Industry
                "Healthcare",

                // Seniority level
                "Senior",

                // Company size
                null,

                // Certifications
                List.of(),

                // Benefits and perks
                null,

                // Legal compliance notes
                null,

                // Job summary
                "Seeking a Senior Frontend Engineer with React, " +
                        "TypeScript, Next.js, and web performance experience.",

                // Suggested skills
                List.of(
                        "React",
                        "TypeScript",
                        "Next.js",
                        "Testing",
                        "Collaboration",
                        "Ownership"
                ),

                // Also consider
                List.of(
                        "Web performance",
                        "GraphQL",
                        "System design",
                        "Stakeholder management"
                ),

                // AI usage
                new JdParsingResponse.Usage(
                        100L,
                        200L,
                        300L,
                        500L
                )
        );

        log.debug(
                "Mock JD parsing response prepared successfully. " +
                        "hardSkillsCount={}, softSkillsCount={}, " +
                        "suggestedSkillsCount={}, alsoConsiderCount={}",
                response.hardSkills().size(),
                response.softSkills().size(),
                response.suggestedSkills().size(),
                response.alsoConsider().size()
        );

        return response;
    }
}