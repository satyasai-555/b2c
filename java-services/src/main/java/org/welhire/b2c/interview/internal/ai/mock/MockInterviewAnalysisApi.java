package org.welhire.b2c.interview.internal.ai.mock;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.welhire.b2c.interview.QuestionCategory;
import org.welhire.b2c.interview.exceptions.InterviewSessionException;
import org.welhire.b2c.interview.internal.ai.client.InterviewAnalysisApi;
import org.welhire.b2c.interview.internal.ai.dto.InterviewAnalysisResponse;
import org.welhire.b2c.interview.internal.ai.dto.JdBasedInterviewAnalysisRequest;
import org.welhire.b2c.interview.internal.ai.dto.RoleBasedInterviewAnalysisRequest;
import org.welhire.b2c.interview.internal.document.InterviewAnswerDocument;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;
import org.welhire.b2c.interview.internal.repository.InterviewAnswerRepository;
import org.welhire.b2c.interview.internal.repository.InterviewQuestionsRepository;

import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@RequiredArgsConstructor
public class MockInterviewAnalysisApi implements InterviewAnalysisApi {

    private final InterviewQuestionsRepository
            interviewQuestionsRepository;

    private final InterviewAnswerRepository
            interviewAnswerRepository;

    @Override
    public InterviewAnalysisResponse analyzeRoleBased(

            URI uri,

            RoleBasedInterviewAnalysisRequest request
    ) {

        return generateAnalysis(
                request.interviewSessionId()
        );
    }

    @Override
    public InterviewAnalysisResponse analyzeJdBased(

            URI uri,

            JdBasedInterviewAnalysisRequest request
    ) {

        return generateAnalysis(
                request.interviewSessionId()
        );
    }

    private InterviewAnalysisResponse generateAnalysis(
            UUID interviewSessionId
    ) {

        log.info(
                "Processing mock interview analysis. " +
                        "interviewSessionId={}",
                interviewSessionId
        );

        InterviewQuestionsDocument document =
                interviewQuestionsRepository
                        .findById(interviewSessionId)
                        .orElseThrow(
                                this::invalidInterviewContext
                        );

        if (document.getCandidateId() == null
                || document.getQuestions() == null
                || document.getQuestions().isEmpty()
                || !document.isQuestionExecutionCompleted()
                || document.getCurrentQuestionId() != null) {

            throw invalidInterviewContext();
        }

        List<InterviewAnswerDocument> answers =
                interviewAnswerRepository
                        .findByInterviewSessionIdAndCandidateIdOrderBySequenceNumberAsc(
                                interviewSessionId,
                                document.getCandidateId()
                        );

        if (answers == null || answers.isEmpty()) {

            throw invalidInterviewContext();
        }

        Set<UUID> answeredQuestionIds =
                answers.stream()
                        .map(
                                InterviewAnswerDocument::getQuestionId
                        )
                        .collect(Collectors.toSet());

        List<InterviewQuestionsDocument.Question>
                evaluatedQuestions =
                document.getQuestions()
                        .stream()
                        .filter(question ->
                                answeredQuestionIds.contains(
                                        question.getQuestionId()
                                )
                        )
                        .sorted(
                                Comparator.comparingInt(
                                        InterviewQuestionsDocument
                                                .Question::getSequenceNumber
                                )
                        )
                        .toList();

        if (evaluatedQuestions.isEmpty()
                || evaluatedQuestions.size()
                != answeredQuestionIds.size()
                || answeredQuestionIds.size()
                != answers.size()) {

            throw invalidInterviewContext();
        }

        var questionReviews =
                evaluatedQuestions.stream()
                        .map(this::createQuestionReview)
                        .toList();

        var response =
                new InterviewAnalysisResponse(

                        new InterviewAnalysisResponse
                                .InterviewPerformance(
                                65,
                                "Average"
                        ),

                        new InterviewAnalysisResponse
                                .Summary(
                                "Mock evaluation for local development. " +
                                        "This is not an actual AI assessment."
                        ),

                        new InterviewAnalysisResponse
                                .PerformanceAtAGlance(

                                new InterviewAnalysisResponse
                                        .PerformanceScore(65),

                                new InterviewAnalysisResponse
                                        .PerformanceScore(70)
                        ),

                        createSkillAnalysis(
                                evaluatedQuestions,
                                QuestionCategory.TECHNICAL_SKILL,
                                90
                        ),

                        createSkillAnalysis(
                                evaluatedQuestions,
                                QuestionCategory.SOFT_SKILL,
                                80
                        ),

                        createSkillAnalysis(
                                evaluatedQuestions,
                                QuestionCategory.BEHAVIORAL_COMPETENCY,
                                85
                        ),

                        List.of(
                                new InterviewAnalysisResponse.Feedback(
                                        "Clear understanding",
                                        "Illustrative positive feedback."
                                ),

                                new InterviewAnalysisResponse.Feedback(
                                        "Structured response",
                                        "Illustrative feedback on answer structure."
                                )
                        ),

                        List.of(
                                new InterviewAnalysisResponse.Feedback(
                                        "Provide practical examples",
                                        "Illustrative improvement feedback."
                                ),

                                new InterviewAnalysisResponse.Feedback(
                                        "Explain trade-offs",
                                        "Illustrative feedback on decision-making."
                                )
                        ),

                        new InterviewAnalysisResponse
                                .QuestionByQuestionReview(

                                questionReviews.size(),

                                questionReviews
                        )
                );

        log.info(
                "Mock interview analysis generated. " +
                        "interviewSessionId={}, totalQuestionsAnalyzed={}",
                interviewSessionId,
                questionReviews.size()
        );

        return response;
    }

    private InterviewAnalysisResponse.SkillAnalysis
    createSkillAnalysis(

            List<InterviewQuestionsDocument.Question> questions,

            QuestionCategory category,

            int totalScore
    ) {

        List<InterviewAnalysisResponse.Skill> skills =
                questions.stream()
                        .filter(question ->
                                question.getCategory() == category
                        )
                        .filter(question ->
                                question.getSkills() != null
                        )
                        .flatMap(question ->
                                question.getSkills().stream()
                        )
                        .filter(skill ->
                                skill != null && !skill.isBlank()
                        )
                        .distinct()
                        .map(skill ->
                                new InterviewAnalysisResponse.Skill(
                                        skill,
                                        85,
                                        "Advanced"
                                )
                        )
                        .toList();

        return new InterviewAnalysisResponse.SkillAnalysis(

                skills.isEmpty()
                        ? 0
                        : totalScore,

                skills
        );
    }

    private InterviewAnalysisResponse.QuestionReview
    createQuestionReview(
            InterviewQuestionsDocument.Question question
    ) {

        return new InterviewAnalysisResponse.QuestionReview(

                question.getQuestionId(),

                70,

                "Illustrative ideal answer for local testing.",

                question.getKeyCriterionChecklist() == null
                        ? List.of()
                        : List.copyOf(
                        question.getKeyCriterionChecklist()
                ),

                "Illustrative common mistake.",

                List.of(
                        "Illustrative concept requiring improvement"
                )
        );
    }

    private InterviewSessionException invalidInterviewContext() {

        return new InterviewSessionException(
                InterviewSessionException.Code
                        .INTERVIEW_ANALYSIS_REQUEST_FAILED,
                "Mock interview analysis context is unavailable"
        );
    }
}