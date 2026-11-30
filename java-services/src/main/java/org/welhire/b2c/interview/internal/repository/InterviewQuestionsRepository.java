package org.welhire.b2c.interview.internal.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.welhire.b2c.interview.internal.document.InterviewQuestionsDocument;

import java.util.Optional;

public interface InterviewQuestionsRepository
        extends MongoRepository<InterviewQuestionsDocument, String> {

    Optional<InterviewQuestionsDocument>
    findByInterviewSessionIdAndCandidateId(
            String interviewSessionId,
            String candidateId
    );

    boolean existsByInterviewSessionIdAndCandidateId(
            String interviewSessionId,
            String candidateId
    );
}