import { Router, type Request, type Response, type NextFunction } from "express";
import { CandidateMethods } from "../shared/methodologies.js";
import { isCompactJwt, verifyKeycloakToken } from "../modules/auth/keycloak.js";

const required = (value: unknown, name: string) => { if (typeof value !== "string" || !value.trim()) throw new Error(`${name} is required`); return value.trim(); };
const authenticatedSubject = (request: Request) => required(request.keycloakUser?.sub, "authenticated subject");
const candidateId = async (request: Request, candidates: CandidateMethods) => (await candidates.getCandidateBySubject(authenticatedSubject(request))).id;
const asyncRoute = (handler: (request: Request, response: Response) => Promise<unknown>) => (request: Request, response: Response, next: NextFunction) => Promise.resolve(handler(request, response)).catch(next);

export const createRoutes = (candidates: CandidateMethods) => {
  const router = Router();
  router.post("/api/v1/auth/session", asyncRoute(async (request, response) => { const user = await verifyKeycloakToken(request.header("authorization")); const guest = required(request.body.guestSessionId, "guestSessionId"); const candidate = await candidates.claimCandidate(guest, user.email, required(user.sub, "subject")); response.json({ success: true, data: { candidate, subject: user.sub } }); }));
  router.use("/api/v1/candidates", (request, _response, next) => {
    if (request.path === "/guest") { next(); return; }
    const bearer=request.header("authorization");
    void (isCompactJwt(bearer)
      ? verifyKeycloakToken(bearer).then((user) => {
          request.keycloakUser = user;
          next();
        })
      : Promise.reject(new Error("Authentication required")))
      .catch(() => next(new Error("Authentication required")));
  });
  router.get("/health", (_request, response) => response.json({ status: "ok", service: "candidate-flow" }));
  router.post("/api/v1/candidates/guest", asyncRoute(async (request, response) => { response.status(201).json({ success: true, data: await candidates.createOrUpdateGuest(required(request.body.guestSessionId, "guestSessionId"), request.body) }); }));
  router.get("/api/v1/candidates/me", asyncRoute(async (request, response) => response.json({ success: true, data: await candidates.getCandidate(await candidateId(request, candidates)) })));
  router.get("/api/v1/candidates/me/referrals", asyncRoute(async (request, response) => {
    const id = await candidateId(request, candidates);
    const aggregate = await candidates.getCandidate(id);
    const source = aggregate.candidate.name || aggregate.candidate.email.split("@")[0] || id;
    const nameSlug = source.toLowerCase().normalize("NFKD").replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
    const slug = `${nameSlug || "candidate"}-${id.replace(/[^a-z0-9]/gi, "").slice(0, 8).toLowerCase()}`;
    response.json({ success: true, data: { credits: 0, invited: 0, joined: 0, earned: 0, link: `welhire.ai/r/${slug || id}`, friends: [] } });
  }));
  router.patch("/api/v1/candidates/me", asyncRoute(async (request, response) => response.json({ success: true, data: await candidates.updateCandidate(await candidateId(request, candidates), request.body) })));
  router.post("/api/v1/candidates/me/cv", asyncRoute(async (request, response) => response.status(201).json({ success: true, data: await candidates.uploadCv(await candidateId(request, candidates), request.body) })));
  router.put("/api/v1/candidates/me/cv/association", asyncRoute(async (request, response) => response.json({ success: true, data: await candidates.associateCv(await candidateId(request, candidates), request.body) })));
  router.put("/api/v1/candidates/me/answers", asyncRoute(async (request, response) => response.json({ success: true, data: await candidates.saveAnswers(await candidateId(request, candidates), request.body) })));
  return router;
};
