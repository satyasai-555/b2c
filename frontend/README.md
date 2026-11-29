# WelHire B2C Portal

The WelHire candidate portal is a React application built with React Router, Vite, TypeScript, and Tailwind CSS. Browser interactions, authentication, media capture, CV analysis, interviews, and reports run through regular React components and the Node-backed APIs.

## Features

- Hot Module Replacement (HMR)
- Asset bundling and optimization with Vite
- Data loading and mutations
- TypeScript by default
- TailwindCSS for styling
- [React Router docs](https://reactrouter.com/)

## Getting Started

### Installation

Install the dependencies:

```bash
npm install
```

### Development

Start the development server with HMR:

```bash
npm run dev
```

Your application will be available at `http://localhost:5173`.

## Building for Production

Create a production build:

```bash
npm run build
```

## Running Production Build

Run the production server:

```bash
npm start
```

## Styling

This template comes with [Tailwind CSS](https://tailwindcss.com/) already configured for a simple default starting experience. You can use whatever CSS framework you prefer.

---

Built with ❤️ using React Router.
# WelHire B2C — Batch 13A

Apply the files from this archive relative to your existing frontend root (the folder containing package.json). This is a patch, not a replacement project. No package dependencies or backend changes are required.

## Files

- NEW `src/features/interview/types/interviewSession.ts`
- NEW `src/features/interview/types/interviewEvaluation.ts`
- NEW `src/features/interview/types/interviewRecording.ts`
- NEW `src/services/interviewApi.ts`
- REPLACE `src/services/interviewApiClient.ts`
- NEW `tests/interview-api.test.mjs`
- NEW `tests/run-interview-api-tests.mjs`
- EXAMPLE `.env.example` — merge only if useful; do not replace `.env.local`.

Keep the existing `src/features/interview/types/interviewSetup.ts`, `src/services/keycloak.ts`, `KeycloakProvider.tsx`, candidate/CV clients, package.json, lockfile and all pages unchanged. `recommendRoleSkills` and `InterviewApiError` remain accessible from the original client import.

## Verification (Windows CMD, frontend root)

```cmd
node -v
npm ci
node tests/run-interview-api-tests.mjs
npm run typecheck
npm run build
```

The Node test runner checks 13 method/route mappings, JSON bodies, bearer authentication, no credentials/caching/redirects, failure and cancellation handling, and no automatic retry. The temporary compiler output is removed automatically. Expected: 23 passing tests. These tests were executed here with Node 22.16.0 and standalone TypeScript 5.8.3. The full React dependency installation and build were not executed; use the supported Node version required by your existing lockfile and the project's installed TypeScript 5.9.3.

## Constraints and outstanding verification

- The new session/recording/evaluation/speech contracts follow the agreed Java DTO and endpoint definitions from the earlier backend batches. The final Java controller/DTO source files were not available in the frontend archive; verify them before connecting screens. TypeScript types are static, not runtime schema validation; the client rejects malformed/non-object JSON but does not validate every field.
- JD text/file parsing, retrieval and editing require the actual final JD controller and DTO definitions. Existing JD UI types have intentionally not been changed. Do not use earlier worker-based JD designs.
- Keycloak token acquisition uses the existing getValidAccessToken() function. Node.js candidate login, identity mapping, CV ownership and candidate profile remain colleague dependencies. This patch does not unify the two authentication mechanisms.
- Error codes/statuses are preserved when available; arbitrary backend messages are replaced by safe UI text. Network failures and client aborts do not imply the backend operation was cancelled. Do not auto-retry mutations or discard the answer token. Review status first when the outcome is uncertain.
- Recording upload URLs and speech tokens are temporary sensitive values; do not store or log them. Azure binary upload is a separate operation for Batch 13E; never attach the Keycloak Authorization header to a SAS URL.
- No frontend PDF or UI integration is included in this foundation batch. Backend modernization remains deferred.
