# Keycloak Authentication and Candidate Integration Contract

## Purpose

This document defines the authenticated candidate flow and the Node-to-Java communication contract.

Java remains the resource server. Java validates the Keycloak JWT and applies its existing candidate-role and resource-ownership rules. Node must not create, replace, or weaken the user's token.

## End-to-end flow

```text
Candidate signs in with Keycloak
        |
        | access token + refresh token
        v
Frontend uses getValidAccessToken()
        |
        | Authorization: Bearer <access-token>
        v
Node validates the access token
        |
        | forwards the same Authorization header unchanged
        v
Java validates the access token again
        |
        v
Java resolves the authenticated candidate and checks ownership
```

The refresh token is used only by the Keycloak frontend adapter to obtain a new access token. It must never be sent to Node or Java.

## Candidate identity

The Keycloak `sub` is the stable authenticated identity and is used to find the application candidate record. The canonical candidate identifier is the MongoDB ObjectId:

```text
candidate.id = 24 lowercase hexadecimal characters
```

Example: `674b01234567890123456789`.

The client must not provide or override `candidateId`. Ownership must always be derived from the authenticated JWT and compared with the owner ID stored on the resource.

## Keycloak token requirements

The access token must have a valid signature, issuer, audience, expiry, non-empty `sub`, candidate role, and email claim. Node validates the token using Keycloak JWKS. Java independently validates the same token; Node validation does not replace Java validation.

## Associate the authenticated user

If the Keycloak user is not yet associated with the existing candidate record:

```http
POST /api/v1/auth/session
Authorization: Bearer <keycloak-access-token>
Content-Type: application/json
```

```json
{
  "guestSessionId": "existing-guest-session-id"
}
```

Response:

```json
{
  "success": true,
  "data": {
    "candidate": {
      "id": "674b01234567890123456789",
      "email": "candidate@example.com",
      "name": "Candidate Name",
      "initials": "CN",
      "currentCvId": "674b01234567890123456780",
      "targetRole": "Senior Java Developer",
      "minExperience": 5,
      "maxExperience": 8,
      "role": "Senior Java Developer",
      "experience": "5-8yrs",
      "location": "Bangalore",
      "createdAt": "2026-12-02T10:00:00.000Z",
      "updatedAt": "2026-12-02T10:05:00.000Z"
    },
    "subject": "keycloak-user-sub"
  }
}
```

This preserves the existing Java-generated CV ID, selected role, and experience range on the authenticated candidate record.

## Authenticated candidate endpoint

### Request

```http
GET /api/v1/candidates/me
Authorization: Bearer <keycloak-access-token>
Accept: application/json
```

No body is required. Candidate identity comes from the JWT `sub` claim.

### Successful response

```http
200 OK
Content-Type: application/json
```

```json
{
  "success": true,
  "data": {
    "candidate": {
      "id": "674b01234567890123456789",
      "guestSessionId": "existing-guest-session-id",
      "email": "candidate@example.com",
      "name": "Candidate Name",
      "initials": "CN",
      "role": "Senior Java Developer",
      "experience": "5-8yrs",
      "location": "Bangalore",
      "currentCvId": "674b01234567890123456780",
      "targetRole": "Senior Java Developer",
      "minExperience": 5,
      "maxExperience": 8,
      "createdAt": "2026-12-02T10:00:00.000Z",
      "updatedAt": "2026-12-02T10:05:00.000Z"
    },
    "cvs": [],
    "interviews": []
  }
}
```

### Required fields

| Field | Type | Meaning |
|---|---|---|
| `candidate.id` | string | Canonical 24-character lowercase ObjectId |
| `candidate.email` | string | Authenticated candidate email |
| `candidate.name` | string | Display name |
| `candidate.initials` | string | Display initials |
| `candidate.currentCvId` | string or `null` | Existing Java-generated CV ObjectId |
| `candidate.targetRole` | string or `null` | Selected target role |
| `candidate.minExperience` | integer or `null` | Minimum experience in years |
| `candidate.maxExperience` | integer or `null` | Maximum experience; `null` means open-ended |
| `candidate.role` | string or `null` | Backward-compatible profile role |
| `candidate.experience` | string or `null` | Backward-compatible experience label |
| `candidate.location` | string or `null` | Candidate location |
| `cvs` | array | Candidate CV records |
| `interviews` | array | Candidate-owned Node interview records |

The frontend uses `candidate.id`, `currentCvId`, `targetRole`, `minExperience`, and `maxExperience` for interview setup context.

## Error responses

Invalid or missing JWT:

```json
{
  "success": false,
  "error": {
    "code": "UNAUTHORIZED",
    "message": "Authentication required"
  }
}
```

No candidate association:

```json
{
  "success": false,
  "error": {
    "code": "CANDIDATE_NOT_FOUND",
    "message": "Candidate profile was not found"
  }
}
```

## Node-to-Java proxy contract

Interview setup, JD parsing, interview execution, question/follow-up operations, recording, speech-token, and evaluation requests must go through Node to Java.

For every proxied request, Node must:

1. require a compact bearer JWT;
2. forward the original `Authorization: Bearer <access-token>` unchanged;
3. never forward the refresh token;
4. never create a client-credentials token;
5. preserve the authenticated user identity and request body.

Java must independently validate the forwarded JWT and resolve the candidate from the authenticated identity. A request-supplied candidate ID must never override that identity.

## Frontend token refresh

The existing `getValidAccessToken()` flow remains authoritative:

```text
init Keycloak -> verify authenticated state -> updateToken(30) -> return access token
```

If refresh fails, the request fails as an authentication error and the user must sign in again. Tokens must not be stored in localStorage or logged.

## Configuration

```text
KEYCLOAK_ISSUER_URL=http://localhost:9095/realms/welhire
KEYCLOAK_JWKS_URL=http://localhost:9095/realms/welhire/protocol/openid-connect/certs
KEYCLOAK_AUDIENCE=welhire-api
JAVA_SERVICE_URL=http://localhost:9001
```

For deployment, use the externally reachable HTTPS Keycloak issuer and JWKS endpoints. Never commit client secrets or SMTP passwords.
