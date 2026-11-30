package org.welhire.b2c.cv.internal.service;

import jakarta.servlet.http.HttpServletRequest;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.welhire.b2c.cv.exceptions.CvUploadException;
import org.welhire.b2c.cv.internal.ai.dto.CvAnalysisRequest;
import org.welhire.b2c.cv.internal.ai.dto.CvAnalysisResponse;
import org.welhire.b2c.cv.internal.ai.dto.CvParsingResponse;
import org.welhire.b2c.cv.internal.document.CvAnalysisDocument;
import org.welhire.b2c.cv.internal.document.ParsedCvDocument;
import org.welhire.b2c.cv.internal.entity.CvGoals;
import org.welhire.b2c.cv.internal.entity.CvUpload;
import org.welhire.b2c.cv.internal.repository.CvGoalsRepository;
import org.welhire.b2c.cv.internal.repository.CvUploadRepository;
import org.welhire.b2c.cv.internal.repository.ParsedCvRepository;
import org.welhire.b2c.cv.internal.web.dto.SaveCvGoalsRequest;
import org.welhire.b2c.guest.GuestAccess;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CvIdentifierMigrationTest {
    private static final UUID UPLOAD_ID = UUID.randomUUID();
    private static final UUID GUEST_ID = UUID.randomUUID();
    private static final String CV_ID = "0123456789abcdef01234567";
    private static final Instant NOW = Instant.parse("2026-11-30T00:00:00Z");

    @Test
    void retainsIndependentRelationalIdAndPublicCvId() {
        var upload = reserve(CV_ID);
        assertEquals(UPLOAD_ID, upload.getId());
        assertEquals(CV_ID, upload.getCvId());
        assertEquals(GUEST_ID, upload.getGuestId());
        assertNull(upload.getFileHash());
    }

    @Test
    void rejectsLegacyUuidAndNonCanonicalCvIds() {
        assertThrows(IllegalArgumentException.class, () -> reserve(UPLOAD_ID.toString()));
        assertThrows(IllegalArgumentException.class, () -> reserve(CV_ID.toUpperCase(java.util.Locale.ROOT)));
        assertThrows(IllegalArgumentException.class, () -> reserve(null));
    }

    @Test
    void usesNativeBsonIdForBothCvDocuments() {
        var parsedData = new CvParsingResponse(null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null);
        var parsed = ParsedCvDocument.create(CV_ID, GUEST_ID, parsedData);
        var request = new CvAnalysisRequest(CV_ID, "Developer", 2, 4, "Hyderabad");
        var response = new CvAnalysisResponse(CV_ID, null, null, null, null, null,
                null, null, null, null, null);
        var analysis = CvAnalysisDocument.create(CV_ID, GUEST_ID, request, response, NOW);
        var converter = converter();
        Document parsedBson = new Document();
        Document analysisBson = new Document();
        converter.write(parsed, parsedBson);
        converter.write(analysis, analysisBson);
        assertEquals(new ObjectId(CV_ID), parsedBson.get("_id"));
        assertEquals(new ObjectId(CV_ID), analysisBson.get("_id"));
        assertEquals(GUEST_ID.toString(), parsedBson.get("guestId"));
        assertEquals(GUEST_ID.toString(), analysisBson.get("guestId"));
        assertEquals(CV_ID, converter.read(ParsedCvDocument.class, parsedBson).getCvId());
        assertEquals(CV_ID, converter.read(CvAnalysisDocument.class, analysisBson).getCvId());
    }

    @Test
    void goalsUseInternalUploadUuidButReturnPublicCvId() {
        var guest = mock(GuestAccess.class);
        var uploads = mock(CvUploadRepository.class);
        var goals = mock(CvGoalsRepository.class);
        var parsed = mock(ParsedCvRepository.class);
        var http = mock(HttpServletRequest.class);
        var upload = reserve(CV_ID);
        upload.markUploaded("test-version", NOW);
        upload.startParsing(NOW);
        upload.markParsingSucceeded(NOW);
        when(guest.requireActiveGuest(http)).thenReturn(GUEST_ID);
        when(uploads.findOwnedUploadForUpdate(CV_ID, GUEST_ID)).thenReturn(Optional.of(upload));
        when(parsed.findByCvIdAndGuestId(CV_ID, GUEST_ID.toString()))
                .thenReturn(Optional.of(mock(ParsedCvDocument.class)));
        when(goals.findById(UPLOAD_ID)).thenReturn(Optional.empty());
        when(goals.save(any(CvGoals.class))).thenAnswer(invocation -> {
            CvGoals saved = invocation.getArgument(0);
            assertEquals(UPLOAD_ID, saved.getCvId());
            return saved;
        });
        var service = new CvGoalsService(guest, uploads, goals, parsed);
        var result = service.save(CV_ID, new SaveCvGoalsRequest("Developer", 2, 4, "Hyderabad"), http);
        assertEquals(CV_ID, result.cvId());
        verify(goals).findById(UPLOAD_ID);
        verify(uploads).findOwnedUploadForUpdate(CV_ID, GUEST_ID);
    }

    @Test
    void statusDoesNotDiscloseCvOwnedByAnotherGuest() {
        var guest = mock(GuestAccess.class);
        var uploads = mock(CvUploadRepository.class);
        var http = mock(HttpServletRequest.class);
        when(guest.requireActiveGuest(http)).thenReturn(GUEST_ID);
        when(uploads.findByCvIdAndGuestId(CV_ID, GUEST_ID)).thenReturn(Optional.empty());
        var service = new CvUploadStatusService(guest, uploads);
        var failure = assertThrows(CvUploadException.class, () -> service.getStatus(CV_ID, http));
        assertEquals("CV_UPLOAD_NOT_FOUND", failure.getCode());
    }

    private static CvUpload reserve(String cvId) {
        return CvUpload.reserve(UPLOAD_ID, cvId, GUEST_ID, "test.pdf", "application/pdf",
                1024, "cvs/" + cvId + "/original.pdf", NOW);
    }

    private static MappingMongoConverter converter() {
        var conversions = MongoCustomConversions.create(adapter -> {});
        var context = new MongoMappingContext();
        context.setSimpleTypeHolder(conversions.getSimpleTypeHolder());
        context.afterPropertiesSet();
        var converter = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, context);
        converter.setCustomConversions(conversions);
        converter.afterPropertiesSet();
        return converter;
    }
}
