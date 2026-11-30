package org.welhire.b2c.interview.internal.document;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.welhire.b2c.interview.internal.model.AnswerSubmissionToken;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class InterviewIdentifierMappingTest {

    @Test
    void shouldMapJdIdToNativeBsonAndCandidateReferenceToString() {
        String jdId = new ObjectId().toHexString();
        String candidateId = new ObjectId().toHexString();
        ParsedJdDocument jd = new ParsedJdDocument();
        jd.setJdId(jdId);
        jd.setCandidateId(candidateId);
        MappingMongoConverter converter = converter();
        Document bson = new Document();
        converter.write(jd, bson);
        assertEquals(new ObjectId(jdId), bson.get("_id"));
        assertEquals(candidateId, bson.get("candidateId"));
        assertEquals(jdId, converter.read(ParsedJdDocument.class, bson).getJdId());
    }

    @Test
    void shouldMapSessionPrimaryKeyButKeepEmbeddedQuestionIdAsString() {
        String sessionId = new ObjectId().toHexString();
        String questionId = new ObjectId().toHexString();
        InterviewQuestionsDocument questions = new InterviewQuestionsDocument();
        questions.setInterviewSessionId(sessionId);
        InterviewQuestionsDocument.Question question = new InterviewQuestionsDocument.Question();
        question.setQuestionId(questionId);
        questions.setQuestions(List.of(question));
        questions.setCurrentQuestionId(questionId);
        Document bson = new Document();
        converter().write(questions, bson);
        assertEquals(new ObjectId(sessionId), bson.get("_id"));
        assertEquals(questionId, bson.get("currentQuestionId"));
        assertEquals(questionId, bson.getList("questions", Document.class).getFirst().get("questionId"));
    }

    @Test
    void shouldPreserveDeterministicUuidAnswerTokens() {
        String questionId = new ObjectId().toHexString();
        UUID main = AnswerSubmissionToken.mainQuestion(questionId);
        assertEquals(main, AnswerSubmissionToken.mainQuestion(questionId));
        assertEquals(3, main.version());
        assertNotEquals(main, AnswerSubmissionToken.followUp(questionId, 0));
        assertNotEquals(AnswerSubmissionToken.followUp(questionId, 0),
                AnswerSubmissionToken.followUp(questionId, 1));
    }

    private MappingMongoConverter converter() {
        MongoCustomConversions conversions =
                MongoCustomConversions.create(adapter -> {});

        MongoMappingContext context = new MongoMappingContext();
        context.setSimpleTypeHolder(conversions.getSimpleTypeHolder());
        context.afterPropertiesSet();

        MappingMongoConverter converter =
                new MappingMongoConverter(
                        NoOpDbRefResolver.INSTANCE, context);

        converter.setCustomConversions(conversions);
        converter.afterPropertiesSet();

        return converter;
    }
}
