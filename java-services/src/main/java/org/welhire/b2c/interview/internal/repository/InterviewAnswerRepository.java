package org.welhire.b2c.interview.internal.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.welhire.b2c.interview.internal.document.InterviewAnswerDocument;

import java.util.List;
import java.util.UUID;

public interface InterviewAnswerRepository
        extends MongoRepository<InterviewAnswerDocument, UUID> {

    List<InterviewAnswerDocument>
    findByInterviewSessionIdAndCandidateIdOrderBySequenceNumberAsc(
            UUID interviewSessionId,
            UUID candidateId
    );
}