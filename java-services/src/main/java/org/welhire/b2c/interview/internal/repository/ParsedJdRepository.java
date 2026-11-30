package org.welhire.b2c.interview.internal.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.welhire.b2c.interview.internal.document.ParsedJdDocument;

import java.util.Optional;

public interface ParsedJdRepository
        extends MongoRepository<ParsedJdDocument, String> {

    Optional<ParsedJdDocument> findByJdIdAndCandidateId(
            String jdId,
            String candidateId
    );

    boolean existsByJdIdAndCandidateId(
            String jdId,
            String candidateId
    );
}