package org.welhire.b2c.interview.internal.web.controller;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.welhire.b2c.interview.RecordingType;
import org.welhire.b2c.interview.internal.service.*;
import org.welhire.b2c.interview.internal.web.dto.*;
import org.welhire.b2c.shared.security.CandidateAccess;

import java.net.URI;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(
        path = "/api/v1/interview",
        produces = MediaType.APPLICATION_JSON_VALUE
)
public class InterviewSessionController {

    private final InterviewSessionService interviewSessionService;
    private final InterviewStartService interviewStartService;
    private final InterviewQuestionService interviewQuestionService;
    private final InterviewLifecycleService interviewLifecycleService;
    private final InterviewSpeechService interviewSpeechService;
    private final InterviewRecordingService interviewRecordingService;
    private final InterviewEvaluationService interviewEvaluationService;
    private final CandidateAccess candidateAccess;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<InterviewSessionResponseDto> createSession(
            @Valid @RequestBody InterviewSessionRequestDto request
    ) {

        var candidate = candidateAccess.requireCandidate();

        String candidateId = candidate.id();
        String cvId = candidate.currentCvId();

        if (cvId == null || cvId.isBlank()) {

            log.warn(
                    "Interview creation rejected. " +
                            "No current CV associated with candidate. " +
                            "candidateId={}",
                    candidateId
            );

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Candidate does not have an active CV"
            );
        }

        log.info(
                "Interview session creation request accepted. " +
                        "candidateId={}, cvId={}, jdId={}, interviewType={}",
                candidateId,
                cvId,
                request.jdId(),
                request.interviewType()
        );

        InterviewSessionResponseDto response =
                interviewSessionService.createSession(
                        candidateId,
                        cvId,
                        request
                );

        URI location = URI.create(
                "/api/v1/interview/" + response.interviewSessionId()
        );

        return ResponseEntity
                .created(location)
                .body(response);
    }

    @GetMapping("/{interviewSessionId}")
    public ResponseEntity<InterviewSessionResponseDto> getSession(
            @PathVariable("interviewSessionId")
            @Pattern(regexp = "[0-9a-f]{24}") String interviewSessionId
    ) {

        String candidateId =
                candidateAccess.requireCandidateId();

        log.info(
                "Interview session retrieval request accepted. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        InterviewSessionResponseDto response =
                interviewSessionService.getSession(
                        candidateId,
                        interviewSessionId
                );

        return ResponseEntity.ok(response);
    }

    @PostMapping("/{interviewSessionId}/start")
    public ResponseEntity<InterviewStartResponseDto> startSession(
            @PathVariable("interviewSessionId")
            @Pattern(regexp = "[0-9a-f]{24}") String interviewSessionId
    ) {

        String candidateId =
                candidateAccess.requireCandidateId();

        log.info(
                "Interview start request accepted. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        InterviewStartResponseDto response =
                interviewStartService.startSession(
                        candidateId,
                        interviewSessionId
                );

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{interviewSessionId}/questions/current")
    public ResponseEntity<InterviewProgressResponseDto> getCurrentQuestion(
            @PathVariable("interviewSessionId")
            @Pattern(regexp = "[0-9a-f]{24}") String interviewSessionId
    ) {

        String candidateId =
                candidateAccess.requireCandidateId();

        log.info(
                "Current interview question request accepted. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        return ResponseEntity.ok(
                interviewQuestionService.getCurrentQuestion(
                        candidateId,
                        interviewSessionId
                )
        );
    }

    @PostMapping(
            path = "/{interviewSessionId}/answers",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<InterviewProgressResponseDto> submitAnswer(
            @PathVariable("interviewSessionId")
            @Pattern(regexp = "[0-9a-f]{24}") String interviewSessionId,

            @Valid
            @RequestBody
            InterviewAnswerRequestDto request
    ) {

        String candidateId =
                candidateAccess.requireCandidateId();

        log.info(
                "Interview answer submission request accepted. " +
                        "candidateId={}, interviewSessionId={}, questionId={}",
                candidateId,
                interviewSessionId,
                request.questionId()
        );

        return ResponseEntity.ok(
                interviewQuestionService.submitAnswer(
                        candidateId,
                        interviewSessionId,
                        request
                )
        );
    }

    @PostMapping("/{interviewSessionId}/complete")
    public ResponseEntity<InterviewSessionResponseDto> completeSession(
            @PathVariable("interviewSessionId")
            @Pattern(regexp = "[0-9a-f]{24}") String interviewSessionId
    ) {

        String candidateId =
                candidateAccess.requireCandidateId();

        log.info(
                "Interview completion request accepted. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        InterviewSessionResponseDto response =
                interviewLifecycleService.completeSession(
                        candidateId,
                        interviewSessionId
                );

        log.info(
                "Interview completion committed. " +
                        "candidateId={}, interviewSessionId={}, status={}",
                candidateId,
                interviewSessionId,
                response.status()
        );

        return ResponseEntity.ok(response);
    }

    @PostMapping("/{interviewSessionId}/terminate")
    public ResponseEntity<InterviewSessionResponseDto> terminateSession(
            @PathVariable("interviewSessionId")
            @Pattern(regexp = "[0-9a-f]{24}") String interviewSessionId
    ) {

        String candidateId =
                candidateAccess.requireCandidateId();

        log.info(
                "Interview termination request accepted. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        InterviewSessionResponseDto response =
                interviewLifecycleService.terminateSession(
                        candidateId,
                        interviewSessionId
                );

        log.info(
                "Interview termination committed. " +
                        "candidateId={}, interviewSessionId={}, status={}",
                candidateId,
                interviewSessionId,
                response.status()
        );

        return ResponseEntity.ok(response);
    }

    @PostMapping("/{interviewSessionId}/speech-token")
    public ResponseEntity<SpeechTokenResponseDto> generateSpeechToken(
            @PathVariable("interviewSessionId")
            @Pattern(regexp = "[0-9a-f]{24}") String interviewSessionId
    ) {

        String candidateId =
                candidateAccess.requireCandidateId();

        log.info(
                "Interview Speech token request accepted. " +
                        "candidateId={}, interviewSessionId={}",
                candidateId,
                interviewSessionId
        );

        SpeechTokenResponseDto response =
                interviewSpeechService.generateSpeechToken(
                        candidateId,
                        interviewSessionId
                );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    @PostMapping(
            path = "/{interviewSessionId}/recordings/{recordingType}/upload",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<RecordingUploadResponseDto> createRecordingUpload(

            @PathVariable("interviewSessionId")
            @Pattern(regexp = "[0-9a-f]{24}") String interviewSessionId,

            @PathVariable("recordingType")
            RecordingType recordingType,

            @Valid @RequestBody
            RecordingUploadRequestDto request
    ) {

        String candidateId =
                candidateAccess.requireCandidateId();

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(
                        interviewRecordingService.createUpload(
                                candidateId,
                                interviewSessionId,
                                recordingType,
                                request
                        )
                );
    }

    @PostMapping(
            path = "/{interviewSessionId}/recordings/{recordingType}/complete",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<InterviewSessionResponseDto> completeRecordingUpload(

            @PathVariable("interviewSessionId")
            @Pattern(regexp = "[0-9a-f]{24}") String interviewSessionId,

            @PathVariable("recordingType")
            RecordingType recordingType,

            @Valid @RequestBody
            RecordingCompleteRequestDto request
    ) {

        String candidateId =
                candidateAccess.requireCandidateId();

        return ResponseEntity.ok(
                interviewRecordingService.completeUpload(
                        candidateId,
                        interviewSessionId,
                        recordingType,
                        request
                )
        );
    }

    @PostMapping(
            path = "/{interviewSessionId}/evaluation"
    )
    public ResponseEntity<InterviewEvaluationResponseDto>
    evaluateInterview(

            @PathVariable("interviewSessionId")
            @Pattern(regexp = "[0-9a-f]{24}") String interviewSessionId
    ) {

        String candidateId =
                candidateAccess.requireCandidateId();

        InterviewEvaluationResponseDto response =
                interviewEvaluationService
                        .evaluateInterviewReport(

                                candidateId,

                                interviewSessionId
                        );

        return ResponseEntity.ok()

                .cacheControl(CacheControl.noStore())

                .body(response);
    }

    @GetMapping(
            path = "/{interviewSessionId}/evaluation"
    )
    public ResponseEntity<InterviewEvaluationResponseDto>
    getInterviewEvaluation(

            @PathVariable("interviewSessionId")
            @Pattern(regexp = "[0-9a-f]{24}") String interviewSessionId
    ) {

        String candidateId =
                candidateAccess.requireCandidateId();

        InterviewEvaluationResponseDto response =
                interviewEvaluationService
                        .getInterviewEvaluation(

                                candidateId,

                                interviewSessionId
                        );

        return ResponseEntity.ok()

                .cacheControl(CacheControl.noStore())

                .body(response);
    }
}