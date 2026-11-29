package org.welhire.b2c.interview.internal.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.welhire.b2c.interview.internal.document.ParsedJdDocument;

import java.util.Optional;
import java.util.UUID;

public interface ParsedJdRepository
        extends MongoRepository<ParsedJdDocument, UUID> {

    Optional<ParsedJdDocument> findByJdIdAndCandidateId(
            UUID jdId,
            UUID candidateId
    );

    boolean existsByJdIdAndCandidateId(
            UUID jdId,
            UUID candidateId
    );
}