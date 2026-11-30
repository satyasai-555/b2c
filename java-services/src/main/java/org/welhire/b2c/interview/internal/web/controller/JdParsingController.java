package org.welhire.b2c.interview.internal.web.controller;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingRequest;
import org.welhire.b2c.interview.internal.service.JdParsingService;
import org.welhire.b2c.interview.internal.web.dto.ParsedJdResponseDto;
import org.welhire.b2c.interview.internal.web.dto.UpdateJdRequestDto;
import org.welhire.b2c.shared.security.CandidateAccess;


// Import CandidateAccess from its existing package.

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(
        path = "/api/v1/jds",
        produces = MediaType.APPLICATION_JSON_VALUE
)
public class JdParsingController {

    private final JdParsingService jdParsingService;

    private final CandidateAccess candidateAccess;

    @PostMapping(
            path = "/parse",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ParsedJdResponseDto parseText(
            @Valid @RequestBody JdParsingRequest request
    ) {

        log.debug("Received text-based JD parsing request");

        String candidateId = candidateAccess.requireCandidateId();

        log.info(
                "Text-based JD parsing request accepted. candidateId={}",
                candidateId
        );

        return jdParsingService.parseText(
                candidateId,
                request
        );
    }

    @PostMapping(
            path = "/parse",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ParsedJdResponseDto parseFile(
            @RequestPart("file") MultipartFile file
    ) {

        log.debug("Received file-based JD parsing request");

        String candidateId = candidateAccess.requireCandidateId();

        log.info(
                "File-based JD parsing request accepted. candidateId={}",
                candidateId
        );

        return jdParsingService.parseFile(
                candidateId,
                file
        );
    }

    @GetMapping("/{jdId}")
    public ParsedJdResponseDto getJd(
            @PathVariable("jdId") @Pattern(regexp = "[0-9a-f]{24}") String jdId
    ) {

        log.debug(
                "Received JD retrieval request. jdId={}",
                jdId
        );

        String candidateId = candidateAccess.requireCandidateId();

        log.info(
                "JD retrieval request accepted. " +
                        "candidateId={}, jdId={}",
                candidateId,
                jdId
        );

        return jdParsingService.getJd(
                candidateId,
                jdId
        );
    }

    @PatchMapping(
            path = "/{jdId}",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ParsedJdResponseDto updateJd(
            @PathVariable("jdId") @Pattern(regexp = "[0-9a-f]{24}") String jdId,
            @Valid @RequestBody UpdateJdRequestDto request
    ) {

        log.debug(
                "Received JD details update request. jdId={}",
                jdId
        );

        String candidateId = candidateAccess.requireCandidateId();

        log.info(
                "JD details update request accepted. " +
                        "candidateId={}, jdId={}",
                candidateId,
                jdId
        );

        return jdParsingService.updateJd(
                candidateId,
                jdId,
                request
        );
    }
}