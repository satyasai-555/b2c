package org.welhire.b2c.interview.internal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.welhire.b2c.interview.exceptions.JdParsingException;
import org.welhire.b2c.interview.internal.ai.client.JdParsingClient;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingRequest;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingResponse;
import org.welhire.b2c.interview.internal.document.ParsedJdDocument;
import org.welhire.b2c.interview.internal.document.ParsedJdDocument.CandidateProvidedField;
import org.welhire.b2c.interview.internal.mapper.JdParsingMapper;
import org.welhire.b2c.interview.internal.repository.ParsedJdRepository;
import org.welhire.b2c.interview.internal.validator.JdFileValidator;
import org.welhire.b2c.interview.internal.web.dto.ParsedJdResponseDto;
import org.welhire.b2c.interview.internal.web.dto.UpdateJdRequestDto;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;

@Slf4j
@Service
@RequiredArgsConstructor
public class JdParsingService {

    private final ObjectProvider<JdParsingClient> jdParsingClientProvider;
    private final JdFileValidator jdFileValidator;
    private final JdParsingMapper jdParsingMapper;
    private final ParsedJdRepository parsedJdRepository;
    private final MongoTemplate mongoTemplate;

    public ParsedJdResponseDto parseText(
            UUID candidateId,
            JdParsingRequest request
    ) {

        return executeParsing(
                candidateId,
                ParsedJdDocument.SourceType.TEXT,
                (client, jdId) -> client.parseText(request)
        );
    }

    public ParsedJdResponseDto parseFile(
            UUID candidateId,
            MultipartFile file
    ) {

        return executeParsing(
                candidateId,
                ParsedJdDocument.SourceType.FILE,
                (client, jdId) -> {

                    log.debug(
                            "Initiating JD file validation. " +
                                    "candidateId={}, jdId={}",
                            candidateId,
                            jdId
                    );

                    Resource resource =
                            jdFileValidator.validateAndPrepare(file);

                    log.debug(
                            "JD file validated and prepared for AI parsing. " +
                                    "candidateId={}, jdId={}",
                            candidateId,
                            jdId
                    );

                    return client.parseFile(resource);
                }
        );
    }

    public ParsedJdResponseDto updateJd(
            UUID candidateId,
            UUID jdId,
            UpdateJdRequestDto request
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating JD details update. candidateId={}, jdId={}",
                candidateId,
                jdId
        );

        try {

            validateCandidateId(candidateId);

            if (jdId == null || request == null) {

                throw new JdParsingException(
                        JdParsingException.Code.INVALID_REQUEST,
                        "JD ID and update request are required"
                );
            }

            Update update = new Update();

            List<Criteria> conditions = new ArrayList<>();

            Set<CandidateProvidedField> updatedFields =
                    EnumSet.noneOf(CandidateProvidedField.class);

            conditions.add(
                    Criteria.where("jdId").is(jdId)
                            .and("candidateId").is(candidateId)
            );

            log.debug(
                    "Preparing JD field updates. candidateId={}, jdId={}",
                    candidateId,
                    jdId
            );

            prepareFieldUpdate(
                    update,
                    conditions,
                    updatedFields,
                    "jobTitle",
                    request.jobTitle(),
                    CandidateProvidedField.JOB_TITLE
            );

            prepareFieldUpdate(
                    update,
                    conditions,
                    updatedFields,
                    "companyName",
                    request.companyName(),
                    CandidateProvidedField.COMPANY_NAME
            );

            prepareFieldUpdate(
                    update,
                    conditions,
                    updatedFields,
                    "seniorityLevel",
                    request.seniorityLevel(),
                    CandidateProvidedField.SENIORITY_LEVEL
            );

            prepareFieldUpdate(
                    update,
                    conditions,
                    updatedFields,
                    "yearsOfExperience",
                    request.yearsOfExperience(),
                    CandidateProvidedField.YEARS_OF_EXPERIENCE
            );

            prepareFieldUpdate(
                    update,
                    conditions,
                    updatedFields,
                    "workLocation",
                    request.workLocation(),
                    CandidateProvidedField.WORK_LOCATION
            );

            prepareFieldUpdate(
                    update,
                    conditions,
                    updatedFields,
                    "workMode",
                    request.workMode(),
                    CandidateProvidedField.WORK_MODE
            );

            if (updatedFields.isEmpty()) {

                throw new JdParsingException(
                        JdParsingException.Code.INVALID_REQUEST,
                        "At least one JD field must be provided"
                );
            }

            update.set("updatedAt", Instant.now());

            update.addToSet("candidateProvidedFields")
                    .each(updatedFields.toArray());

            Query query = new Query(
                    new Criteria().andOperator(conditions)
            );

            log.info(
                    "Initiating atomic JD update. " +
                            "candidateId={}, jdId={}, updatedFields={}",
                    candidateId,
                    jdId,
                    updatedFields
            );

            long persistenceStartTime = System.nanoTime();

            ParsedJdDocument updatedDocument =
                    mongoTemplate.findAndModify(
                            query,
                            update,
                            FindAndModifyOptions.options()
                                    .returnNew(true)
                                    .upsert(false),
                            ParsedJdDocument.class
                    );

            if (updatedDocument == null) {

                log.debug(
                        "JD update conditions not satisfied. " +
                                "candidateId={}, jdId={}",
                        candidateId,
                        jdId
                );

                if (!parsedJdRepository
                        .existsByJdIdAndCandidateId(jdId, candidateId)) {

                    throw new JdParsingException(
                            JdParsingException.Code.JD_NOT_FOUND,
                            "Job description not found"
                    );
                }

                throw new JdParsingException(
                        JdParsingException.Code.JD_UPDATE_CONFLICT,
                        "AI-extracted JD fields cannot be overwritten"
                );
            }

            log.info(
                    "JD details persisted successfully. " +
                            "candidateId={}, jdId={}, updatedFields={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    updatedFields,
                    elapsedMillis(persistenceStartTime)
            );

            ParsedJdResponseDto response =
                    jdParsingMapper.toResponseDto(updatedDocument);

            log.info(
                    "JD details update completed successfully. " +
                            "candidateId={}, jdId={}, updatedFieldsCount={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    updatedFields.size(),
                    elapsedMillis(startTime)
            );

            return response;

        } catch (AccessDeniedException exception) {

            log.warn(
                    "JD update access denied. " +
                            "candidateId={}, jdId={}, durationMs={}",
                    candidateId,
                    jdId,
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (JdParsingException exception) {

            log.warn(
                    "JD details update failed. " +
                            "candidateId={}, jdId={}, errorCode={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (DataAccessException exception) {

            log.error(
                    "JD details persistence failed. " +
                            "candidateId={}, jdId={}, exceptionType={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new JdParsingException(
                    JdParsingException.Code.PERSISTENCE_FAILED,
                    "Unable to update job description",
                    exception
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected JD details update failure. " +
                            "candidateId={}, jdId={}, exceptionType={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw exception;
        }
    }

    private void prepareFieldUpdate(
            Update update,
            List<Criteria> conditions,
            Set<CandidateProvidedField> updatedFields,
            String fieldName,
            String value,
            CandidateProvidedField providedField
    ) {

        if (value == null) {
            return;
        }

        if (value.isBlank()) {

            throw new JdParsingException(
                    JdParsingException.Code.INVALID_REQUEST,
                    fieldName + " must not be blank"
            );
        }

        conditions.add(
                new Criteria().orOperator(
                        Criteria.where(fieldName).is(null),
                        Criteria.where("candidateProvidedFields")
                                .is(providedField)
                )
        );

        update.set(fieldName, value.strip());

        updatedFields.add(providedField);
    }

    private ParsedJdResponseDto executeParsing(
            UUID candidateId,
            ParsedJdDocument.SourceType sourceType,
            BiFunction<JdParsingClient, UUID, JdParsingResponse> parsingOperation
    ) {

        long startTime = System.nanoTime();

        UUID jdId = UUID.randomUUID();

        log.info(
                "Initiating JD parsing workflow. " +
                        "candidateId={}, jdId={}, sourceType={}",
                candidateId,
                jdId,
                sourceType
        );

        try {

            validateCandidateId(candidateId);

            log.debug(
                    "Candidate identity validated successfully. " +
                            "candidateId={}, jdId={}",
                    candidateId,
                    jdId
            );

            JdParsingClient client = requireJdParsingClient();

            log.debug(
                    "JD parsing client resolved successfully. " +
                            "candidateId={}, jdId={}, sourceType={}",
                    candidateId,
                    jdId,
                    sourceType
            );

            log.info(
                    "Initiating synchronous JD parsing operation. " +
                            "candidateId={}, jdId={}, sourceType={}",
                    candidateId,
                    jdId,
                    sourceType
            );

            long parsingStartTime = System.nanoTime();

            JdParsingResponse aiResponse =
                    parsingOperation.apply(client, jdId);

            log.info(
                    "JD parsing operation completed successfully. " +
                            "candidateId={}, jdId={}, sourceType={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    sourceType,
                    elapsedMillis(parsingStartTime)
            );

            log.debug(
                    "Mapping AI response to parsed JD document. " +
                            "candidateId={}, jdId={}",
                    candidateId,
                    jdId
            );

            ParsedJdDocument document =
                    jdParsingMapper.toDocument(
                            aiResponse,
                            jdId,
                            candidateId,
                            sourceType,
                            Instant.now()
                    );

            log.debug(
                    "Parsed JD document mapping completed successfully. " +
                            "candidateId={}, jdId={}",
                    candidateId,
                    jdId
            );

            log.info(
                    "Initiating parsed JD persistence. " +
                            "candidateId={}, jdId={}, sourceType={}",
                    candidateId,
                    jdId,
                    sourceType
            );

            long persistenceStartTime = System.nanoTime();

            ParsedJdDocument savedDocument =
                    parsedJdRepository.insert(document);

            log.info(
                    "Parsed JD persisted successfully. " +
                            "candidateId={}, jdId={}, sourceType={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    sourceType,
                    elapsedMillis(persistenceStartTime)
            );

            log.debug(
                    "Mapping persisted JD to frontend response DTO. " +
                            "candidateId={}, jdId={}",
                    candidateId,
                    jdId
            );

            ParsedJdResponseDto response =
                    jdParsingMapper.toResponseDto(savedDocument);

            log.info(
                    "JD parsing workflow completed successfully. " +
                            "candidateId={}, jdId={}, sourceType={}, " +
                            "suggestedSkillsCount={}, alsoConsiderCount={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    sourceType,
                    response.suggestedSkills().size(),
                    response.alsoConsider().size(),
                    elapsedMillis(startTime)
            );

            return response;

        } catch (AccessDeniedException exception) {

            log.warn(
                    "JD parsing workflow access denied. " +
                            "candidateId={}, jdId={}, sourceType={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    sourceType,
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (JdParsingException exception) {

            log.warn(
                    "JD parsing workflow failed. " +
                            "candidateId={}, jdId={}, sourceType={}, " +
                            "errorCode={}, durationMs={}",
                    candidateId,
                    jdId,
                    sourceType,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (DataAccessException exception) {

            log.error(
                    "Parsed JD persistence failed. " +
                            "candidateId={}, jdId={}, sourceType={}, " +
                            "exceptionType={}, durationMs={}",
                    candidateId,
                    jdId,
                    sourceType,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new JdParsingException(
                    JdParsingException.Code.PERSISTENCE_FAILED,
                    "Unable to persist parsed job description",
                    exception
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected JD parsing workflow failure. " +
                            "candidateId={}, jdId={}, sourceType={}, " +
                            "exceptionType={}, durationMs={}",
                    candidateId,
                    jdId,
                    sourceType,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw exception;
        }
    }

    public ParsedJdResponseDto getJd(
            UUID candidateId,
            UUID jdId
    ) {

        long startTime = System.nanoTime();

        log.info(
                "Initiating candidate-owned JD retrieval. " +
                        "candidateId={}, jdId={}",
                candidateId,
                jdId
        );

        try {

            validateCandidateId(candidateId);

            if (jdId == null) {

                throw new JdParsingException(
                        JdParsingException.Code.INVALID_REQUEST,
                        "Job description ID is required"
                );
            }

            log.debug(
                    "Initiating JD ownership-based database lookup. " +
                            "candidateId={}, jdId={}",
                    candidateId,
                    jdId
            );

            long retrievalStartTime = System.nanoTime();

            ParsedJdDocument document =
                    parsedJdRepository
                            .findByJdIdAndCandidateId(jdId, candidateId)
                            .orElseThrow(() ->
                                    new JdParsingException(
                                            JdParsingException.Code.JD_NOT_FOUND,
                                            "Job description not found"
                                    )
                            );

            log.debug(
                    "Candidate-owned JD retrieved successfully. " +
                            "candidateId={}, jdId={}, durationMs={}",
                    candidateId,
                    jdId,
                    elapsedMillis(retrievalStartTime)
            );

            log.debug(
                    "Mapping retrieved JD to frontend response DTO. " +
                            "candidateId={}, jdId={}",
                    candidateId,
                    jdId
            );

            ParsedJdResponseDto response =
                    jdParsingMapper.toResponseDto(document);

            log.info(
                    "JD retrieval completed successfully. " +
                            "candidateId={}, jdId={}, durationMs={}",
                    candidateId,
                    jdId,
                    elapsedMillis(startTime)
            );

            return response;

        } catch (AccessDeniedException exception) {

            log.warn(
                    "JD retrieval access denied. " +
                            "candidateId={}, jdId={}, durationMs={}",
                    candidateId,
                    jdId,
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (JdParsingException exception) {

            log.warn(
                    "JD retrieval failed. " +
                            "candidateId={}, jdId={}, errorCode={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    exception.getCode(),
                    elapsedMillis(startTime)
            );

            throw exception;

        } catch (DataAccessException exception) {

            log.error(
                    "JD retrieval database operation failed. " +
                            "candidateId={}, jdId={}, exceptionType={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw new JdParsingException(
                    JdParsingException.Code.PERSISTENCE_FAILED,
                    "Unable to retrieve job description",
                    exception
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Unexpected JD retrieval failure. " +
                            "candidateId={}, jdId={}, exceptionType={}, " +
                            "durationMs={}",
                    candidateId,
                    jdId,
                    exception.getClass().getSimpleName(),
                    elapsedMillis(startTime)
            );

            throw exception;
        }
    }

    private JdParsingClient requireJdParsingClient() {

        JdParsingClient client =
                jdParsingClientProvider.getIfAvailable();

        if (client == null) {

            throw new JdParsingException(
                    JdParsingException.Code.SERVICE_UNAVAILABLE,
                    "Job description parsing service is unavailable"
            );
        }

        return client;
    }

    private void validateCandidateId(UUID candidateId) {

        if (candidateId == null) {

            throw new AccessDeniedException(
                    "Candidate identity could not be resolved"
            );
        }
    }

    private long elapsedMillis(long startTime) {

        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}