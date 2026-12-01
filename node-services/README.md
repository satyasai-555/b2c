# WelHire node services

This Node service owns candidate creation, CV metadata, answers, and interview APIs. User authentication and email OTP are handled by Keycloak. Node validates Keycloak bearer tokens and does not generate OTPs or application session tokens.

Run with `npm install`, copy `.env.example` to `.env`, then run `npm run dev`. The default URL is `http://localhost:9002`.

Flow: create a guest candidate, upload CV metadata, save answers, then use Keycloak email OTP authentication before protected candidate and interview operations.

The repository interface is the database seam. Add a production database adapter when the database integration is ready.
