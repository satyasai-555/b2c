package org.welhire.b2c.interview.internal.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.welhire.b2c.interview.internal.document.InterviewEvaluationDocument;

import java.util.Optional;
import java.util.UUID;

public interface InterviewEvaluationRepository
        extends MongoRepository<
        InterviewEvaluationDocument,
        UUID
        > {

    Optional<InterviewEvaluationDocument>
    findByInterviewEvaluationIdAndInterviewSessionIdAndCandidateId(
            UUID interviewEvaluationId,
            UUID interviewSessionId,
            UUID candidateId
    );

    Optional<InterviewEvaluationDocument>
    findByInterviewSessionIdAndCandidateId(
            UUID interviewSessionId,
            UUID candidateId
    );
}