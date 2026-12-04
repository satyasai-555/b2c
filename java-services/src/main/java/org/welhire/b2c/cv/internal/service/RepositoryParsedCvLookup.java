package org.welhire.b2c.cv.internal.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.welhire.b2c.cv.ParsedCvLookup;
import org.welhire.b2c.cv.internal.repository.ParsedCvRepository;

@Service
@RequiredArgsConstructor
class RepositoryParsedCvLookup implements ParsedCvLookup {
    private final ParsedCvRepository parsedCvRepository;

    @Override
    public boolean existsParsedCv(String cvId) {
        return parsedCvRepository.existsById(cvId);
    }
}
