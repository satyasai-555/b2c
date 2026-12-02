import express, { type NextFunction, type Request, type Response } from "express";
import cors from "cors";
import { CandidateMethods } from "../modules/candidates/candidate.service.js";
import { db } from "../shared/database/database.js";
import { createRoutes } from "../modules/candidates/candidate.routes.js";
import { interviewRoutes } from "../modules/interviews/interview.routes.js";
import { javaBffRoutes } from "./java-bff.routes.js";
import type { KeycloakUser } from "../modules/auth/keycloak.js";
import { isCompactJwt, verifyKeycloakToken } from "../modules/auth/keycloak.js";

declare global {
  namespace Express {
    interface Request { keycloakUser?: KeycloakUser; authenticatedCandidateId?: string; }
  }
}

export const repository = db;
export const candidates = new CandidateMethods(db);
export const app = express();
app.use(cors({ origin: process.env.FRONTEND_ORIGIN?.split(",") ?? true }));
app.use(express.json({ limit: "2mb" }));

app.use(createRoutes(candidates));
app.use("/api/v1/candidates/me/interviews", async (request, _response, next) => {
  try {
    const user = await verifyKeycloakToken(request.header("authorization"));
    if (!isCompactJwt(request.header("authorization")) || !user.sub) throw new Error("Authentication required");
    request.keycloakUser = user;
    request.authenticatedCandidateId = (await candidates.getCandidateBySubject(user.sub)).id;
    next();
  } catch { next(new Error("Authentication required")); }
});
app.use(javaBffRoutes());
app.use(interviewRoutes());
app.use((error: unknown, _request: Request, response: Response, _next: NextFunction) => { const message = error instanceof Error ? error.message : "Unexpected server error"; const status = message === "Authentication required" ? 401 : message.includes("required") || message.includes("Invalid") ? 400 : message.includes("not found") ? 404 : 500; response.status(status).json({ success: false, error: { code: status === 500 ? "INTERNAL_ERROR" : status === 401 ? "UNAUTHORIZED" : "VALIDATION_ERROR", message } }); });
