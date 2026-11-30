package org.welhire.b2c.interview.internal.model;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class AnswerSubmissionToken {

    private AnswerSubmissionToken() {
    }

    public static UUID mainQuestion(String questionId) {

        return generate(
                questionId + ":MAIN"
        );
    }

    public static UUID followUp(
            String questionId,
            int listPosition
    ) {

        if (listPosition < 0) {

            throw new IllegalArgumentException(
                    "Invalid follow-up list position"
            );
        }

        return generate(
                questionId
                        + ":FOLLOW_UP:"
                        + listPosition
        );
    }

    private static UUID generate(String value) {

        return UUID.nameUUIDFromBytes(
                value.getBytes(StandardCharsets.UTF_8)
        );
    }
}