package org.welhire.b2c.interview.internal.web.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.welhire.b2c.interview.internal.ai.dto.RoleSkillsRequest;
import org.welhire.b2c.interview.internal.service.RoleSkillsService;
import org.welhire.b2c.interview.internal.web.dto.RoleSkillsResponseDto;
import org.welhire.b2c.shared.security.CandidateAccess;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/interview-setups")
public class InterviewSetupController {

    private final RoleSkillsService roleSkillsService;
    private final CandidateAccess candidateAccess;

    @PostMapping("/role-skills")
    public ResponseEntity<RoleSkillsResponseDto> recommendRoleSkills(
            @Valid @RequestBody RoleSkillsRequest request
    ) {

        log.info("Received role skills recommendation request");

        candidateAccess.requireCandidateSubject();

        log.debug("Authenticated candidate access verified");

        log.debug("Delegating role skills recommendation to service layer");

        RoleSkillsResponseDto response =
                roleSkillsService.recommendSkills(request);

        log.info(
                "Role skills recommendation request completed. " +
                        "status=200, suggestedSkillsCount={}, " +
                        "alsoConsiderCount={}",
                response.suggestedSkills().size(),
                response.alsoConsider().size()
        );

        return ResponseEntity.ok(response);
    }
}