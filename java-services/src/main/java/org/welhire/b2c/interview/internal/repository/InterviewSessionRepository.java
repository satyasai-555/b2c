package org.welhire.b2c.interview.internal.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.welhire.b2c.interview.InterviewEvaluationStatus;
import org.welhire.b2c.interview.InterviewStatus;
import org.welhire.b2c.interview.InterviewType;
import org.welhire.b2c.interview.RecordingType;
import org.welhire.b2c.interview.internal.model.InterviewSession;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class InterviewSessionRepository {

    private final JdbcTemplate jdbcTemplate;

    private static final String INSERT_CONFIGURED_SQL = """
            INSERT INTO interview_sessions
            (
                interview_session_id,
                candidate_id,
                cv_id,
                jd_id,
                interview_type,
                target_role,
                min_experience,
                max_experience,
                selected_skills,
                status,
                created_at,
                updated_at
            )
            VALUES (
                ?, ?, ?, ?, ?, ?, ?, ?, ?,
                'CONFIGURED', ?, ?
            )
            """;

    private static final String FIND_BY_ID_AND_CANDIDATE_SQL = """
            SELECT
                interview_session_id,
                candidate_id,
                cv_id,
                jd_id,
                interview_type,
                target_role,
                min_experience,
                max_experience,
                selected_skills,
                status,
                total_questions,
                created_at,
                updated_at,
                started_at,
                completed_at,
                terminated_at,
                audio_blob_url,
                video_blob_url,
                audio_updated_at,
                video_updated_at,
                interview_evaluation_id,
                interview_evaluation_status,
                interview_evaluation_updated_at
            FROM interview_sessions
            WHERE interview_session_id = ?
              AND candidate_id = ?
            """;

    private static final String MARK_STARTING_SQL = """
            UPDATE interview_sessions
            SET status = 'STARTING',
                updated_at = ?
            WHERE interview_session_id = ?
              AND candidate_id = ?
              AND status = 'CONFIGURED'
            """;

    private static final String MARK_STARTED_SQL = """
            UPDATE interview_sessions
            SET status = 'STARTED',
                total_questions = ?,
                started_at = ?,
                updated_at = ?
            WHERE interview_session_id = ?
              AND candidate_id = ?
              AND status = 'STARTING'
            """;

    private static final String MARK_START_FAILED_SQL = """
            UPDATE interview_sessions
            SET status = 'START_FAILED',
                updated_at = ?
            WHERE interview_session_id = ?
              AND candidate_id = ?
              AND status = 'STARTING'
            """;

    private static final String MARK_IN_PROGRESS_SQL = """
        UPDATE interview_sessions
        SET status = 'IN_PROGRESS',
            updated_at = ?
        WHERE interview_session_id = ?
          AND candidate_id = ?
          AND status = 'STARTED'
        """;

    private static final String LOCK_SESSION_SQL = """
        SELECT interview_session_id
        FROM interview_sessions
        WHERE interview_session_id = ?
          AND candidate_id = ?
        FOR UPDATE
        """;

    private static final String MARK_COMPLETED_SQL = """
        UPDATE interview_sessions
        SET status = 'COMPLETED',
            completed_at = ?,
            updated_at = ?
        WHERE interview_session_id = ?
          AND candidate_id = ?
          AND status = 'IN_PROGRESS'
        """;

    private static final String MARK_TERMINATED_SQL = """
        UPDATE interview_sessions
        SET status = 'TERMINATED',
            terminated_at = ?,
            updated_at = ?
        WHERE interview_session_id = ?
          AND candidate_id = ?
          AND status IN (
              'CONFIGURED',
              'START_FAILED',
              'STARTED',
              'IN_PROGRESS'
          )
        """;

    private static final RowMapper<InterviewSession> ROW_MAPPER =
            (resultSet, rowNum) -> new InterviewSession(

                    resultSet.getObject(
                            "interview_session_id", UUID.class
                    ),
                    resultSet.getObject(
                            "candidate_id", UUID.class
                    ),
                    resultSet.getObject(
                            "cv_id", UUID.class
                    ),
                    resultSet.getObject(
                            "jd_id", UUID.class
                    ),
                    InterviewType.valueOf(
                            resultSet.getString("interview_type")
                    ),
                    resultSet.getString("target_role"),
                    resultSet.getObject(
                            "min_experience", Integer.class
                    ),
                    resultSet.getObject(
                            "max_experience", Integer.class
                    ),
                    readSelectedSkills(resultSet),

                    InterviewStatus.valueOf(
                            resultSet.getString("status")
                    ),
                    resultSet.getObject(
                            "total_questions", Integer.class
                    ),
                    readInstant(resultSet, "created_at"),
                    readInstant(resultSet, "updated_at"),
                    readInstant(resultSet, "started_at"),
                    readInstant(resultSet, "completed_at"),
                    readInstant(resultSet, "terminated_at"),
                    resultSet.getString("audio_blob_url"),
                    resultSet.getString("video_blob_url"),
                    readInstant(resultSet, "audio_updated_at"),
                    readInstant(resultSet, "video_updated_at"),
                    resultSet.getObject(
                            "interview_evaluation_id",
                            UUID.class
                    ),
                    InterviewEvaluationStatus.valueOf(
                            resultSet.getString("interview_evaluation_status")
                    ),
                    readInstant(
                            resultSet,
                            "interview_evaluation_updated_at"
                    )
            );

    private static final String UPDATE_AUDIO_URL_SQL = """
        UPDATE interview_sessions
        SET audio_blob_url = ?,
            audio_updated_at = ?,
            updated_at = GREATEST(updated_at, ?)
        WHERE interview_session_id = ?
          AND candidate_id = ?
          AND audio_blob_url IS NULL
          AND started_at IS NOT NULL
          AND status IN ('COMPLETED', 'TERMINATED')
        """;

    private static final String UPDATE_VIDEO_URL_SQL = """
        UPDATE interview_sessions
        SET video_blob_url = ?,
            video_updated_at = ?,
            updated_at = GREATEST(updated_at, ?)
        WHERE interview_session_id = ?
          AND candidate_id = ?
          AND video_blob_url IS NULL
          AND started_at IS NOT NULL
          AND status IN ('COMPLETED', 'TERMINATED')
        """;

    public int insertConfigured(InterviewSession session) {

        if (session.status() != InterviewStatus.CONFIGURED) {

            throw new IllegalArgumentException(
                    "New interview session must be CONFIGURED"
            );
        }

        Integer affectedRows = jdbcTemplate.execute(
                (ConnectionCallback<Integer>) connection -> {

                    try (var statement = connection.prepareStatement(
                            INSERT_CONFIGURED_SQL
                    )) {

                        Array skillsArray = connection.createArrayOf(
                                "text",
                                session.selectedSkills()
                                        .toArray(String[]::new)
                        );

                        try {

                            statement.setObject(
                                    1, session.interviewSessionId()
                            );

                            statement.setObject(
                                    2, session.candidateId()
                            );

                            statement.setObject(
                                    3, session.cvId()
                            );

                            statement.setObject(
                                    4, session.jdId()
                            );

                            statement.setString(
                                    5, session.interviewType().name()
                            );

                            statement.setString(
                                    6, session.targetRole()
                            );

                            statement.setObject(
                                    7, session.minExperience()
                            );

                            statement.setObject(
                                    8, session.maxExperience()
                            );

                            statement.setArray(
                                    9, skillsArray
                            );

                            statement.setObject(
                                    10, toOffsetDateTime(
                                            session.createdAt()
                                    )
                            );

                            statement.setObject(
                                    11, toOffsetDateTime(
                                            session.updatedAt()
                                    )
                            );

                            return statement.executeUpdate();

                        } finally {

                            skillsArray.free();
                        }
                    }
                }
        );

        return Objects.requireNonNull(affectedRows);
    }

    public Optional<InterviewSession>
    findByInterviewSessionIdAndCandidateId(
            UUID interviewSessionId,
            UUID candidateId
    ) {

        return jdbcTemplate.query(
                        FIND_BY_ID_AND_CANDIDATE_SQL,
                        ROW_MAPPER,
                        interviewSessionId,
                        candidateId
                )
                .stream()
                .findFirst();
    }

    public int markStarting(
            UUID interviewSessionId,
            UUID candidateId,
            Instant updatedAt
    ) {

        return jdbcTemplate.update(
                MARK_STARTING_SQL,
                toOffsetDateTime(updatedAt),
                interviewSessionId,
                candidateId
        );
    }

    public int markStarted(
            UUID interviewSessionId,
            UUID candidateId,
            int totalQuestions,
            Instant startedAt
    ) {

        if (totalQuestions <= 0) {

            throw new IllegalArgumentException(
                    "Total questions must be greater than zero"
            );
        }

        OffsetDateTime timestamp =
                toOffsetDateTime(startedAt);

        return jdbcTemplate.update(
                MARK_STARTED_SQL,
                totalQuestions,
                timestamp,
                timestamp,
                interviewSessionId,
                candidateId
        );
    }

    public int markStartFailed(
            UUID interviewSessionId,
            UUID candidateId,
            Instant updatedAt
    ) {

        return jdbcTemplate.update(
                MARK_START_FAILED_SQL,
                toOffsetDateTime(updatedAt),
                interviewSessionId,
                candidateId
        );
    }

    public int markInProgress(
            UUID interviewSessionId,
            UUID candidateId,
            Instant updatedAt
    ) {

        return jdbcTemplate.update(
                MARK_IN_PROGRESS_SQL,
                toOffsetDateTime(updatedAt),
                interviewSessionId,
                candidateId
        );
    }

    public Optional<InterviewSession>
    findByInterviewSessionIdAndCandidateIdForUpdate(
            UUID interviewSessionId,
            UUID candidateId
    ) {

        var dataSource = jdbcTemplate.getDataSource();

        if (dataSource == null
                || !TransactionSynchronizationManager
                .isActualTransactionActive()
                || !TransactionSynchronizationManager
                .hasResource(dataSource)) {

            throw new IllegalStateException(
                    "Active JDBC transaction is required for session locking"
            );
        }

        List<UUID> lockedSessions = jdbcTemplate.queryForList(
                LOCK_SESSION_SQL,
                UUID.class,
                interviewSessionId,
                candidateId
        );

        if (lockedSessions.isEmpty()) {

            return Optional.empty();
        }

        return findByInterviewSessionIdAndCandidateId(
                interviewSessionId,
                candidateId
        );
    }

    public int markCompleted(
            UUID interviewSessionId,
            UUID candidateId,
            Instant completedAt
    ) {

        return jdbcTemplate.update(
                MARK_COMPLETED_SQL,
                toOffsetDateTime(completedAt),
                toOffsetDateTime(completedAt),
                interviewSessionId,
                candidateId
        );
    }

    public int markTerminated(
            UUID interviewSessionId,
            UUID candidateId,
            Instant terminatedAt
    ) {

        return jdbcTemplate.update(
                MARK_TERMINATED_SQL,
                toOffsetDateTime(terminatedAt),
                toOffsetDateTime(terminatedAt),
                interviewSessionId,
                candidateId
        );
    }

    public int saveRecordingUrl(
            UUID interviewSessionId,
            UUID candidateId,
            RecordingType recordingType,
            String blobUrl,
            Instant updatedAt
    ) {

        String sql = switch (recordingType) {
            case AUDIO -> UPDATE_AUDIO_URL_SQL;
            case VIDEO -> UPDATE_VIDEO_URL_SQL;
        };

        return jdbcTemplate.update(
                sql,
                blobUrl,
                toOffsetDateTime(updatedAt),
                toOffsetDateTime(updatedAt),
                interviewSessionId,
                candidateId
        );
    }

    public int markInterviewEvaluationProcessing(
            UUID interviewSessionId,
            UUID candidateId,
            UUID interviewEvaluationId,
            Instant updatedAt
    ) {

        String sql = """
            UPDATE interview_sessions
            SET interview_evaluation_id = ?,
                interview_evaluation_status = 'PROCESSING',
                interview_evaluation_updated_at = ?,
                updated_at = GREATEST(updated_at, ?)
            WHERE interview_session_id = ?
              AND candidate_id = ?
              AND status = 'COMPLETED'
              AND interview_evaluation_status IN (
                    'NOT_STARTED',
                    'FAILED'
              )
            """;

        OffsetDateTime timestamp =
                OffsetDateTime.ofInstant(
                        updatedAt,
                        ZoneOffset.UTC
                );

        return jdbcTemplate.update(
                sql,
                interviewEvaluationId,
                timestamp,
                timestamp,
                interviewSessionId,
                candidateId
        );
    }

    public int markInterviewEvaluationCompleted(
            UUID interviewSessionId,
            UUID candidateId,
            UUID interviewEvaluationId,
            Instant updatedAt
    ) {

        String sql = """
            UPDATE interview_sessions
            SET interview_evaluation_status = 'COMPLETED',
                interview_evaluation_updated_at = ?,
                updated_at = GREATEST(updated_at, ?)
            WHERE interview_session_id = ?
              AND candidate_id = ?
              AND interview_evaluation_id = ?
              AND status = 'COMPLETED'
              AND interview_evaluation_status = 'PROCESSING'
            """;

        OffsetDateTime timestamp =
                OffsetDateTime.ofInstant(
                        updatedAt,
                        ZoneOffset.UTC
                );

        return jdbcTemplate.update(
                sql,
                timestamp,
                timestamp,
                interviewSessionId,
                candidateId,
                interviewEvaluationId
        );
    }

    public int markInterviewEvaluationFailed(
            UUID interviewSessionId,
            UUID candidateId,
            UUID interviewEvaluationId,
            Instant updatedAt
    ) {

        String sql = """
            UPDATE interview_sessions
            SET interview_evaluation_status = 'FAILED',
                interview_evaluation_updated_at = ?,
                updated_at = GREATEST(updated_at, ?)
            WHERE interview_session_id = ?
              AND candidate_id = ?
              AND interview_evaluation_id = ?
              AND status = 'COMPLETED'
              AND interview_evaluation_status = 'PROCESSING'
            """;

        OffsetDateTime timestamp =
                OffsetDateTime.ofInstant(
                        updatedAt,
                        ZoneOffset.UTC
                );

        return jdbcTemplate.update(
                sql,
                timestamp,
                timestamp,
                interviewSessionId,
                candidateId,
                interviewEvaluationId
        );
    }

    private static List<String> readSelectedSkills(
            ResultSet resultSet
    ) throws SQLException {

        Array skillsArray =
                resultSet.getArray("selected_skills");

        try {

            String[] selectedSkills =
                    (String[]) skillsArray.getArray();

            return List.copyOf(
                    Arrays.asList(selectedSkills)
            );

        } finally {

            skillsArray.free();
        }
    }

    private static Instant readInstant(
            ResultSet resultSet,
            String columnName
    ) throws SQLException {

        OffsetDateTime timestamp =
                resultSet.getObject(
                        columnName,
                        OffsetDateTime.class
                );

        return timestamp != null
                ? timestamp.toInstant()
                : null;
    }

    private static OffsetDateTime toOffsetDateTime(
            Instant instant
    ) {

        return instant.atOffset(ZoneOffset.UTC);
    }
}