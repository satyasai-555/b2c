package org.welhire.b2c.interview.internal.ai.mock;

import lombok.extern.slf4j.Slf4j;
import org.welhire.b2c.interview.internal.ai.client.QuestionGenerationApi;
import org.welhire.b2c.interview.internal.ai.dto.JdBasedQuestionGenerationRequest;
import org.welhire.b2c.interview.internal.ai.dto.QuestionGenerationResponse;
import org.welhire.b2c.interview.internal.ai.dto.QuestionGenerationResponse.Question;
import org.welhire.b2c.interview.internal.ai.dto.QuestionGenerationResponse.Usage;
import org.welhire.b2c.interview.internal.ai.dto.RoleBasedQuestionGenerationRequest;

import java.net.URI;
import java.util.List;

@Slf4j
public class MockQuestionGenerationApi
        implements QuestionGenerationApi {

    @Override
    public QuestionGenerationResponse generateRoleBased(
            URI uri,
            RoleBasedQuestionGenerationRequest request
    ) {

        log.info(
                "Executing mock role-based question generation. cvId={}",
                request.cvId()
        );

        return buildMockResponse();
    }

    @Override
    public QuestionGenerationResponse generateJdBased(
            URI uri,
            JdBasedQuestionGenerationRequest request
    ) {

        log.info(
                "Executing mock JD-based question generation. " +
                        "cvId={}, jdId={}",
                request.cvId(),
                request.jdId()
        );

        return buildMockResponse();
    }

    private QuestionGenerationResponse buildMockResponse() {

        List<Question> technicalSkillQuestions = List.of(

                new Question(
                        "How would you optimize the performance " +
                                "of a React application?",

                        List.of(
                                "React",
                                "Web performance"
                        ),

                        List.of(
                                "Profiling identifies performance bottlenecks",
                                "Memoization reduces unnecessary re-renders",
                                "Code splitting and lazy loading improve load time",
                                "Performance metrics validate optimization results"
                        )
                ),

                new Question(
                        "How would you implement type-safe components " +
                                "using TypeScript?",

                        List.of(
                                "TypeScript"
                        ),

                        List.of(
                                "Interfaces and types define component props",
                                "Generics enable reusable type-safe components",
                                "Type safety covers state and event handlers",
                                "Specific types prevent unnecessary use of any"
                        )
                )
        );

        List<Question> softSkillQuestions = List.of(

                new Question(
                        "Describe a situation where you collaborated " +
                                "with multiple teams to deliver a project.",

                        List.of(
                                "Collaboration",
                                "Communication"
                        ),

                        List.of(
                                "Project context establishes cross-team collaboration",
                                "Clear communication aligns team objectives",
                                "Dependency management resolves coordination challenges",
                                "Collaboration contributes to measurable outcomes"
                        )
                )
        );

        List<Question> behavioralCompetencyQuestions = List.of(

                new Question(
                        "Tell me about a time you took ownership " +
                                "of a challenging project.",

                        List.of(
                                "Ownership"
                        ),

                        List.of(
                                "Situation establishes the project challenge",
                                "Personal accountability demonstrates ownership",
                                "Proactive actions address obstacles",
                                "Results demonstrate impact and lessons learned"
                        )
                )
        );

        QuestionGenerationResponse response =
                new QuestionGenerationResponse(

                        technicalSkillQuestions,

                        softSkillQuestions,

                        behavioralCompetencyQuestions,

                        new Usage(
                                100L,
                                200L,
                                300L,
                                500L
                        )
                );

        log.info(
                "Mock question generation response prepared successfully. " +
                        "technicalQuestionsCount={}, " +
                        "softSkillQuestionsCount={}, " +
                        "behavioralQuestionsCount={}",
                technicalSkillQuestions.size(),
                softSkillQuestions.size(),
                behavioralCompetencyQuestions.size()
        );

        return response;
    }
}