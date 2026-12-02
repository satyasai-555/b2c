# WelHire node services

This Node service owns candidate creation, CV metadata, answers, and interview APIs. User authentication and email OTP are handled by Keycloak. Node validates Keycloak bearer tokens and does not generate OTPs or application session tokens.

Run with `npm install`, copy `.env.example` to `.env`, then run `npm run dev`. The default URL is `http://localhost:9002`.

Flow: create a guest candidate, upload CV metadata, save answers, then use Keycloak email OTP authentication before protected candidate and interview operations.

Candidate documents are stored in MongoDB in the `candidates` collection. Set `MONGODB_URI` to the same database as Java (`mongodb://localhost:27018/welhire_b2cc` for the local host setup). Docker Compose supplies the Docker host address. Optional `MONGODB_DATABASE` overrides the database in the URI. Node connects and creates indexes before accepting requests; it does not fall back to memory.

Login atomically creates or updates a document by the verified `keycloakSubject`, protected by a unique index. The API `candidate.id` is the hexadecimal form of MongoDB `_id` (ObjectId). `keycloakSubject` is the authentication identity and `currentCvId` references Java's CV; neither replaces the candidate ID. Login refreshes email and `updatedAt`, preserving saved profile fields and CV references. Email alone is not used to merge accounts. Guest records remain separate until a verified guest claim is implemented.

Records returned by the old in-memory adapter were never saved to MongoDB and cannot be recovered after its process stops. The first login using this adapter creates a new persistent ObjectId. Legacy Node CV/interview mock records remain in memory; Java owns the real CV/interview data.

## Local interview testing

For temporary Java interview testing, set `LOCAL_INTERVIEW_TEST_BYPASS=true` in `java-services/.env` and `VITE_LOCAL_INTERVIEW_TEST_BYPASS=true` in `frontend/.env`. Recreate the Java container and restart/reload Vite after changing its environment. The backend flag only applies when `local` is the sole Spring profile. The frontend flag only applies in Vite development builds.

The bypass covers Java `/api/v1/jds/*`, `/api/v1/interview-setups/*`, and `/api/v1/interview` including its nested endpoints. All use demo candidate `000000000000000000000001`. Existing authentication code and normal lifecycle validation remain present. Node candidate APIs and guest CV upload keep their existing behavior. Previously created sessions under a real/local-derived candidate ID remain under that identity; create a new test session after switching modes.

Enable the existing local AI mocks for JD parsing, role skills, question generation, next question, and interview analysis. Device checks, actual recording storage and browser permissions are unchanged; typed answer APIs can test the server lifecycle without browser recording. The unfinished candidate-CV integration check is skipped only in this mode. This is demo identity data, not a verified candidate-CV ownership link.

The local JDBC repository requires `interview_sessions`; additive setup SQL is provided in `java-services/src/main/resources/db/local-interview-test.sql`. Local MongoDB uses standard UUID encoding for answer tokens. Run `node node-services/tests/local-interview-smoke.mjs` from the repository root to test role skills, text/PDF JD parsing and three complete mock interview flows. It creates demo records and leaves them available for inspection.

To restore normal interview authentication, set both test flags to `false`. Also set `LOCAL_ROLE_SKILLS_AUTH_BYPASS=false` to disable the earlier narrower bypass, then recreate Java and reload the frontend. The remaining real candidate identity/CV integration and token audience configuration must be completed for normal authenticated interviews.
