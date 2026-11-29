package org.welhire.b2c.interview.internal.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;

import java.util.Optional;
import java.util.UUID;

public interface InterviewQuestionsRepository
        extends MongoRepository<InterviewQuestionsDocument, UUID> {

    Optional<InterviewQuestionsDocument>
    findByInterviewSessionIdAndCandidateId(
            UUID interviewSessionId,
            UUID candidateId
    );

    boolean existsByInterviewSessionIdAndCandidateId(
            UUID interviewSessionId,
            UUID candidateId
    );
}