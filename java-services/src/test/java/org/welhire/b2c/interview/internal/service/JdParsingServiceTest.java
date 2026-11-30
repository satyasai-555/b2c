package org.welhire.b2c.interview.internal.service;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.welhire.b2c.interview.exceptions.JdParsingException;
import org.welhire.b2c.interview.internal.ai.client.JdParsingClient;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingRequest;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingResponse;
import org.welhire.b2c.interview.internal.ai.mock.MockJdParsingApi;
import org.welhire.b2c.interview.internal.document.ParsedJdDocument;
import org.welhire.b2c.interview.internal.mapper.JdParsingMapper;
import org.welhire.b2c.interview.internal.repository.ParsedJdRepository;
import org.welhire.b2c.interview.internal.validator.JdFileValidator;
import org.welhire.b2c.interview.internal.web.dto.ParsedJdResponseDto;
import org.welhire.b2c.interview.internal.web.dto.UpdateJdRequestDto;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JdParsingServiceTest {

    private static final String CANDIDATE_ID = new ObjectId().toHexString();

    private static final String JD_ID = new ObjectId().toHexString();

    private static final URI MOCK_ENDPOINT =
            URI.create("https://mock.invalid/jd_parsing_main/");

    @Mock
    private ObjectProvider<JdParsingClient> jdParsingClientProvider;

    @Mock
    private JdParsingClient jdParsingClient;

    @Mock
    private JdFileValidator jdFileValidator;

    @Mock
    private ParsedJdRepository parsedJdRepository;

    @Mock
    private MongoTemplate mongoTemplate;

    private final JdParsingMapper jdParsingMapper =
            Mappers.getMapper(JdParsingMapper.class);

    private JdParsingService jdParsingService;

    @BeforeEach
    void setUp() {

        jdParsingService = new JdParsingService(
                jdParsingClientProvider,
                jdFileValidator,
                jdParsingMapper,
                parsedJdRepository,
                mongoTemplate
        );
    }

    @Test
    void shouldParseTextAndPersistJd() {

        JdParsingRequest request =
                new JdParsingRequest(
                        "Looking for a Senior Frontend Engineer"
                );

        JdParsingResponse aiResponse = createAiResponse();

        when(jdParsingClientProvider.getIfAvailable())
                .thenReturn(jdParsingClient);

        when(jdParsingClient.parseText(request))
                .thenReturn(aiResponse);

        when(parsedJdRepository.insert(any(ParsedJdDocument.class)))
                .thenAnswer(invocation -> {
                    ParsedJdDocument document = invocation.getArgument(0);
                    assertNull(document.getJdId());
                    document.setJdId(JD_ID); // Simulate MongoDB-generated ID.
                    return document;
                });

        ParsedJdResponseDto response =
                jdParsingService.parseText(CANDIDATE_ID, request);

        assertEquals(JD_ID, response.jdId());

        assertEquals(aiResponse.jobTitle(), response.jobTitle());

        assertEquals(
                aiResponse.suggestedSkills(),
                response.suggestedSkills()
        );

        verify(parsedJdRepository).insert(
                argThat((ParsedJdDocument document) ->
                        CANDIDATE_ID.equals(document.getCandidateId())
                                && response.jdId().equals(document.getJdId())
                                && document.getSourceType()
                                == ParsedJdDocument.SourceType.TEXT
                                && document.getCreatedAt() != null
                                && document.getUpdatedAt() != null
                )
        );

        verify(jdParsingClient).parseText(request);

        verifyNoInteractions(jdFileValidator);
    }

    @Test
    void shouldParseFileAndPersistJd() {

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "job-description.pdf",
                "application/pdf",
                new byte[]{1, 2, 3}
        );

        Resource resource = mock(Resource.class);

        when(jdParsingClientProvider.getIfAvailable())
                .thenReturn(jdParsingClient);

        when(jdFileValidator.validateAndPrepare(file))
                .thenReturn(resource);

        when(jdParsingClient.parseFile(resource))
                .thenReturn(createAiResponse());

        when(parsedJdRepository.insert(any(ParsedJdDocument.class)))
                .thenAnswer(invocation -> {
                    ParsedJdDocument document = invocation.getArgument(0);
                    assertNull(document.getJdId());
                    document.setJdId(JD_ID); // Simulate MongoDB-generated ID.
                    return document;
                });

        ParsedJdResponseDto response =
                jdParsingService.parseFile(CANDIDATE_ID, file);

        assertEquals(JD_ID, response.jdId());

        assertFalse(response.suggestedSkills().isEmpty());

        verify(jdFileValidator).validateAndPrepare(file);

        verify(jdParsingClient).parseFile(resource);

        verify(parsedJdRepository).insert(
                argThat((ParsedJdDocument document) ->
                        CANDIDATE_ID.equals(document.getCandidateId())
                                && response.jdId().equals(document.getJdId())
                                && document.getSourceType()
                                == ParsedJdDocument.SourceType.FILE
                )
        );
    }

    @Test
    void shouldRejectParsingWhenCandidateIdIsMissing() {

        JdParsingRequest request =
                new JdParsingRequest("Frontend Engineer");

        assertThrows(
                AccessDeniedException.class,
                () -> jdParsingService.parseText(null, request)
        );

        verifyNoInteractions(
                jdParsingClientProvider,
                jdParsingClient,
                parsedJdRepository
        );
    }

    @Test
    void shouldRejectParsingWhenAiIntegrationIsDisabled() {

        JdParsingRequest request =
                new JdParsingRequest("Frontend Engineer");

        when(jdParsingClientProvider.getIfAvailable())
                .thenReturn(null);

        JdParsingException exception = assertThrows(
                JdParsingException.class,
                () -> jdParsingService.parseText(
                        CANDIDATE_ID,
                        request
                )
        );

        assertEquals(
                JdParsingException.Code.SERVICE_UNAVAILABLE,
                exception.getCode()
        );

        verifyNoInteractions(
                jdParsingClient,
                parsedJdRepository
        );
    }

    @Test
    void shouldNotPersistJdWhenAiParsingFails() {

        JdParsingRequest request =
                new JdParsingRequest("Frontend Engineer");

        when(jdParsingClientProvider.getIfAvailable())
                .thenReturn(jdParsingClient);

        when(jdParsingClient.parseText(request))
                .thenThrow(new JdParsingException(
                        JdParsingException.Code.INVALID_RESPONSE,
                        "Invalid AI response"
                ));

        JdParsingException exception = assertThrows(
                JdParsingException.class,
                () -> jdParsingService.parseText(
                        CANDIDATE_ID,
                        request
                )
        );

        assertEquals(
                JdParsingException.Code.INVALID_RESPONSE,
                exception.getCode()
        );

        verifyNoInteractions(parsedJdRepository);
    }

    @Test
    void shouldHandleMongoDbPersistenceFailure() {

        JdParsingRequest request =
                new JdParsingRequest("Frontend Engineer");

        when(jdParsingClientProvider.getIfAvailable())
                .thenReturn(jdParsingClient);

        when(jdParsingClient.parseText(request))
                .thenReturn(createAiResponse());

        when(parsedJdRepository.insert(any(ParsedJdDocument.class)))
                .thenThrow(new DataAccessResourceFailureException(
                        "Database unavailable"
                ));

        JdParsingException exception = assertThrows(
                JdParsingException.class,
                () -> jdParsingService.parseText(
                        CANDIDATE_ID,
                        request
                )
        );

        assertEquals(
                JdParsingException.Code.PERSISTENCE_FAILED,
                exception.getCode()
        );
    }

    @Test
    void shouldRetrieveCandidateOwnedJd() {

        ParsedJdDocument document = createDocument();

        when(parsedJdRepository.findByJdIdAndCandidateId(
                JD_ID,
                CANDIDATE_ID
        )).thenReturn(Optional.of(document));

        ParsedJdResponseDto response =
                jdParsingService.getJd(CANDIDATE_ID, JD_ID);

        assertEquals(JD_ID, response.jdId());

        assertEquals(
                document.getJobTitle(),
                response.jobTitle()
        );

        verifyNoInteractions(
                jdParsingClientProvider,
                jdParsingClient
        );
    }

    @Test
    void shouldRejectRetrievalOfNonOwnedJd() {

        when(parsedJdRepository.findByJdIdAndCandidateId(
                JD_ID,
                CANDIDATE_ID
        )).thenReturn(Optional.empty());

        JdParsingException exception = assertThrows(
                JdParsingException.class,
                () -> jdParsingService.getJd(
                        CANDIDATE_ID,
                        JD_ID
                )
        );

        assertEquals(
                JdParsingException.Code.JD_NOT_FOUND,
                exception.getCode()
        );
    }

    @Test
    void shouldUpdateMissingJdDetailsWithoutCallingAi() {

        ParsedJdDocument document = createDocument();

        document.setCompanyName("Updated Company");

        UpdateJdRequestDto request = new UpdateJdRequestDto(
                null,
                "Updated Company",
                null,
                null,
                null,
                null
        );

        when(mongoTemplate.findAndModify(
                any(Query.class),
                any(Update.class),
                any(FindAndModifyOptions.class),
                eq(ParsedJdDocument.class)
        )).thenReturn(document);

        ParsedJdResponseDto response =
                jdParsingService.updateJd(
                        CANDIDATE_ID,
                        JD_ID,
                        request
                );

        assertEquals(JD_ID, response.jdId());

        assertEquals(
                "Updated Company",
                response.companyName()
        );

        assertEquals(
                document.getSuggestedSkills(),
                response.suggestedSkills()
        );

        verify(mongoTemplate).findAndModify(
                any(Query.class),
                any(Update.class),
                any(FindAndModifyOptions.class),
                eq(ParsedJdDocument.class)
        );

        verifyNoInteractions(
                jdParsingClientProvider,
                jdParsingClient
        );
    }

    @Test
    void shouldRejectEmptyJdUpdate() {

        UpdateJdRequestDto request = new UpdateJdRequestDto(
                null,
                null,
                null,
                null,
                null,
                null
        );

        JdParsingException exception = assertThrows(
                JdParsingException.class,
                () -> jdParsingService.updateJd(
                        CANDIDATE_ID,
                        JD_ID,
                        request
                )
        );

        assertEquals(
                JdParsingException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(mongoTemplate);
    }

    @Test
    void shouldRejectBlankJdField() {

        UpdateJdRequestDto request = new UpdateJdRequestDto(
                null,
                "   ",
                null,
                null,
                null,
                null
        );

        JdParsingException exception = assertThrows(
                JdParsingException.class,
                () -> jdParsingService.updateJd(
                        CANDIDATE_ID,
                        JD_ID,
                        request
                )
        );

        assertEquals(
                JdParsingException.Code.INVALID_REQUEST,
                exception.getCode()
        );

        verifyNoInteractions(mongoTemplate);
    }

    @Test
    void shouldRejectUpdateOfNonOwnedJd() {

        UpdateJdRequestDto request = new UpdateJdRequestDto(
                null,
                "Updated Company",
                null,
                null,
                null,
                null
        );

        when(mongoTemplate.findAndModify(
                any(Query.class),
                any(Update.class),
                any(FindAndModifyOptions.class),
                eq(ParsedJdDocument.class)
        )).thenReturn(null);

        when(parsedJdRepository.existsByJdIdAndCandidateId(
                JD_ID,
                CANDIDATE_ID
        )).thenReturn(false);

        JdParsingException exception = assertThrows(
                JdParsingException.class,
                () -> jdParsingService.updateJd(
                        CANDIDATE_ID,
                        JD_ID,
                        request
                )
        );

        assertEquals(
                JdParsingException.Code.JD_NOT_FOUND,
                exception.getCode()
        );
    }

    @Test
    void shouldRejectOverwritingAiExtractedField() {

        UpdateJdRequestDto request = new UpdateJdRequestDto(
                "Different Job Title",
                null,
                null,
                null,
                null,
                null
        );

        when(mongoTemplate.findAndModify(
                any(Query.class),
                any(Update.class),
                any(FindAndModifyOptions.class),
                eq(ParsedJdDocument.class)
        )).thenReturn(null);

        when(parsedJdRepository.existsByJdIdAndCandidateId(
                JD_ID,
                CANDIDATE_ID
        )).thenReturn(true);

        JdParsingException exception = assertThrows(
                JdParsingException.class,
                () -> jdParsingService.updateJd(
                        CANDIDATE_ID,
                        JD_ID,
                        request
                )
        );

        assertEquals(
                JdParsingException.Code.JD_UPDATE_CONFLICT,
                exception.getCode()
        );
    }

    private JdParsingResponse createAiResponse() {

        return new MockJdParsingApi().parseText(
                MOCK_ENDPOINT,
                new JdParsingRequest("Frontend Engineer")
        );
    }

    private ParsedJdDocument createDocument() {

        ParsedJdDocument document = new ParsedJdDocument();

        document.setJdId(JD_ID);
        document.setCandidateId(CANDIDATE_ID);
        document.setSourceType(ParsedJdDocument.SourceType.TEXT);

        document.setJobTitle("Senior Frontend Engineer");
        document.setCompanyName("Kairo Health");
        document.setYearsOfExperience("4+");

        document.setSuggestedSkills(
                List.of("React", "TypeScript", "Next.js")
        );

        document.setAlsoConsider(
                List.of("GraphQL", "System design")
        );

        document.setCreatedAt(Instant.now());
        document.setUpdatedAt(Instant.now());

        return document;
    }
}