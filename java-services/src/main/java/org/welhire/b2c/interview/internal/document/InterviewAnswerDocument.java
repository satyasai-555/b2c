package org.welhire.b2c.interview.internal.document;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Document(collection = "interview_answers")
public class InterviewAnswerDocument {
    @Id
    private String questionId;
    private String interviewSessionId;
    private String candidateId;
    private Integer sequenceNumber;
    private String answerText;
    private Instant submittedAt;
    private List<FollowUp> followUps = new ArrayList<>();

    /*
     * Technical claim for the AI decision request.
     * Only relevant while this main question is active.
     */
    private UUID decisionAttemptId;

    @Version
    private Long version;

    @Getter
    @Setter
    @NoArgsConstructor
    public static class FollowUp {
        private String question;
        private String answerText;
        private Instant generatedAt;
        private Instant submittedAt;
    }
}