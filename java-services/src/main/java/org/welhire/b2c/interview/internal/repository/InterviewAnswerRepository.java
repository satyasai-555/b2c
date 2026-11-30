package org.welhire.b2c.interview.internal.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.welhire.b2c.interview.internal.document.InterviewAnswerDocument;

import java.util.List;

public interface InterviewAnswerRepository
        extends MongoRepository<InterviewAnswerDocument, String> {

    List<InterviewAnswerDocument>
    findByInterviewSessionIdAndCandidateIdOrderBySequenceNumberAsc(
            String interviewSessionId,
            String candidateId
    );
}