package org.welhire.b2c.interview.internal.document;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.QuestionCategory;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Document(collection = "interview_questions")
public class InterviewQuestionsDocument {
    @Id
    private UUID interviewSessionId;
    private UUID candidateId;
    private InterviewType interviewType;
    private List<Question> questions = List.of();
    private Instant createdAt;
    private UUID currentQuestionId;
    private boolean questionExecutionCompleted;

    @Version
    private Long version;

    @Getter
    @Setter
    @NoArgsConstructor
    public static class Question {
        private UUID questionId;
        private Integer sequenceNumber;
        private QuestionCategory category;
        private String question;
        private List<String> skills = List.of();
        private List<String> keyCriterionChecklist = List.of();
    }
}