package org.welhire.b2c.interview.internal.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.welhire.b2c.interview.internal.document.InterviewEvaluationDocument;

import java.util.Optional;

public interface InterviewEvaluationRepository
        extends MongoRepository<
        InterviewEvaluationDocument,
        String
        > {

    Optional<InterviewEvaluationDocument>
    findByInterviewSessionIdAndCandidateId(
            String interviewSessionId,
            String candidateId
    );
}