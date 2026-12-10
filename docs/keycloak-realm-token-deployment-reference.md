# Keycloak Realm, Token, and Deployment Reference

This document lists where the current local Keycloak realm, client, token-validation, SMTP, and deployment values are stored, and where UAT values must be supplied later.

## 1. Keycloak realm definition

File:

`infra/keycloak/welhire-realm.json`

Current local values:

- Realm name: `welhire`.
- Login theme: `welhire_keycloak_theme`.
- Email theme: `welhire_keycloak_theme`.
- Browser client: `welhire-web`.
- API client/audience: `welhire-api`.
- Local redirect URI: `http://localhost:5173/*`.
- Local web origin: `http://localhost:5173`.
- Local SMTP host: `mailhog`.
- Local SMTP port: `1025`.
- Local SMTP authentication: disabled.
- Local SMTP SSL: disabled.
- Local SMTP STARTTLS: disabled.

This file is imported by Keycloak for local development.

## 2. Keycloak Docker configuration

File:

`docker-compose.yml`

Current local values:

- Keycloak host port: `9095`.
- Keycloak container port: `8080`.
- Keycloak URL: `http://localhost:9095`.
- Realm import directory: `/opt/keycloak/data/import`.
- Local admin username: `admin`.
- Local admin password: `change-me-local-only`.
- Keycloak hostname: `http://localhost:9095`.

The local admin password is for development only and must be replaced with a secret in UAT or production.

## 3. Keycloak Docker image and custom theme

Files:

- `infra/keycloak/Dockerfile`
- `node-services/Welhire-Keyclock config/`

The Dockerfile packages:

- The custom Keycloak provider.
- The `welhire_keycloak_theme` login theme.

## 4. Frontend Keycloak configuration

Template file:

`frontend/.env.example`

Runtime variables:

```text
VITE_KEYCLOAK_ENABLED
VITE_KEYCLOAK_URL
VITE_KEYCLOAK_REALM
VITE_KEYCLOAK_CLIENT_ID
```

Current local defaults are configured for:

```text
VITE_KEYCLOAK_URL=http://localhost:9095
VITE_KEYCLOAK_REALM=welhire
VITE_KEYCLOAK_CLIENT_ID=welhire-web
```

Runtime implementation:

`frontend/src/services/keycloak.ts`

It configures:

- Keycloak browser adapter.
- Authorization Code flow.
- PKCE method `S256`.
- Token refresh.
- Login and logout redirects.

## 5. Keycloak provider and frontend session state

Files:

- `frontend/src/components/auth/KeycloakProvider.tsx`
- `frontend/src/hooks/useCandidateSession.ts`

Responsibilities:

- Initializes Keycloak.
- Tracks authentication readiness.
- Tracks whether the user is authenticated.
- Provides the current access token to API clients.
- Refreshes the token before expiration.
- Clears local session state on logout.

The frontend does not intentionally persist access tokens in localStorage. Keycloak manages the active browser token state.

## 6. Node token validation configuration

Files:

- `node-services/.env`
- `node-services/.env.example`
- `node-services/src/modules/auth/keycloak.ts`

Important variables:

```text
KEYCLOAK_ISSUER_URL
KEYCLOAK_JWKS_URL
KEYCLOAK_AUDIENCE
```

Local expected values:

```text
KEYCLOAK_ISSUER_URL=http://localhost:9095/realms/welhire
KEYCLOAK_JWKS_URL=http://localhost:9095/realms/welhire/protocol/openid-connect/certs
KEYCLOAK_AUDIENCE=welhire-api
```

Node uses these values to validate:

- Token signature through Keycloak JWKS.
- Token issuer.
- Token audience.
- User subject and email claims.

## 7. Java token validation configuration

Files:

- `java-services/src/main/resources/application.yaml`
- `java-services/src/main/resources/application-local.yaml`
- `java-services/.env.example`

Important variables:

```text
KEYCLOAK_ISSUER_URL
KEYCLOAK_API_AUDIENCE
```

Local expected values:

```text
KEYCLOAK_ISSUER_URL=http://localhost:9095/realms/welhire
KEYCLOAK_API_AUDIENCE=welhire-b2c-java
```

Java validates the bearer token before allowing protected CV and interview operations.

## 8. Token request and API usage

The browser obtains tokens from Keycloak using the `welhire-web` public client.

API requests use:

```http
Authorization: Bearer <access-token>
```

The main frontend API clients are:

- `frontend/src/services/cvApiClient.ts`
- `frontend/src/services/interviewApiClient.ts`
- `frontend/src/services/candidateApi.ts`

The frontend token provider is registered by `KeycloakProvider`.

## 9. Local SMTP configuration

Local Keycloak email delivery is configured in:

`infra/keycloak/welhire-realm.json`

Local values:

```text
SMTP host: mailhog
SMTP port: 1025
Authentication: disabled
SSL: disabled
STARTTLS: disabled
MailHog UI: http://localhost:8026
```

MailHog is started by:

`docker-compose.yml`

## 10. UAT SMTP configuration

UAT values must be configured in the UAT Keycloak realm, preferably through deployment secrets or the Keycloak Admin Console.

Expected values:

```text
SMTP host: smtp-mail.outlook.com
SMTP port: 587
SMTP secure/SSL: false
STARTTLS: enabled
SMTP username: authorized UAT mailbox
SMTP password: deployment secret
SMTP from: Notification Service <noreply@welhire.ai>
```

Do not commit the SMTP password to:

- Git.
- `welhire-realm.json`.
- `docker-compose.yml`.
- `.env.example` files.

The mailbox password previously shared for testing should be rotated before UAT deployment.

## 11. UAT values that must be replaced

When UAT values are available, update the deployment environment with:

```text
VITE_KEYCLOAK_URL=https://<uat-keycloak-host>
VITE_KEYCLOAK_REALM=<uat-realm>
VITE_KEYCLOAK_CLIENT_ID=welhire-web

KEYCLOAK_ISSUER_URL=https://<uat-keycloak-host>/realms/<uat-realm>
KEYCLOAK_JWKS_URL=https://<uat-keycloak-host>/realms/<uat-realm>/protocol/openid-connect/certs
KEYCLOAK_AUDIENCE=welhire-api
KEYCLOAK_API_AUDIENCE=welhire-b2c-java
```

Also update the UAT Keycloak client:

- Valid redirect URIs.
- Web origins.
- Post-logout redirect URIs.
- HTTPS-only origins.
- UAT realm SMTP settings.

## 12. Local versus UAT deployment rule

Keep local and UAT configuration separate:

- Local: `welhire-realm.json` with MailHog.
- UAT: separate realm configuration or UAT Admin Console with Outlook SMTP.
- Secrets: deployment secret manager or protected runtime environment variables.
- Redirect URIs: exact UAT HTTPS URLs, not localhost wildcards.

Do not replace local values with UAT values in shared development files unless the team explicitly switches the environment.
