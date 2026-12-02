import { Router, type Request, type Response, type NextFunction } from "express";
import { isCompactJwt } from "../modules/auth/keycloak.js";

const JAVA_SERVICE_URL = process.env.JAVA_SERVICE_URL?.replace(/\/+$/, "");
const PROXY_PREFIXES = ["/v1/csrf", "/v1/cv-uploads", "/v1/interview", "/v1/interview-setups", "/v1/jds"];

function isProxyPath(path: string) { return PROXY_PREFIXES.some((prefix) => path === prefix || path.startsWith(`${prefix}/`)); }
async function bodyBuffer(request: Request) {
  if (request.method === "GET" || request.method === "HEAD") return undefined;
  if (request.is("application/json")) return JSON.stringify(request.body ?? {});
  const chunks: Buffer[] = [];
  for await (const chunk of request) chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk));
  return Buffer.concat(chunks);
}

export const javaBffRoutes = () => {
  const router = Router();
  router.use("/api", async (request: Request, response: Response, next: NextFunction) => {
    if (!isProxyPath(request.path)) { next(); return; }
    try {
      if (!JAVA_SERVICE_URL) throw new Error("JAVA_SERVICE_URL is not configured");
      // Keep the authenticated user's Keycloak access token on the
      // Node -> Java hop. The token is deliberately not replaced with a
      // service-account token: Java uses the user's identity and roles.
      // Java remains responsible for signature, issuer, audience, expiry,
      // and role validation.
      const authorization = request.header("authorization");
      if (!isCompactJwt(authorization)) throw new Error("Authentication required");
      const headers = new Headers();
      for (const name of ["authorization", "cookie", "content-type", "x-csrf-token", "x-xsrf-token", "accept"]) {
        const value = request.header(name);
        if (value) headers.set(name, value);
      }
      const body = await bodyBuffer(request);
      const init: RequestInit = { method: request.method, headers, redirect: "manual" };
      if (body !== undefined) init.body = body;
      const upstream = await fetch(`${JAVA_SERVICE_URL}${request.originalUrl}`, init);
      response.status(upstream.status);
      const contentType = upstream.headers.get("content-type");
      if (contentType) response.setHeader("content-type", contentType);
      const cookies = upstream.headers.getSetCookie?.() ?? [];
      if (cookies.length) response.setHeader("set-cookie", cookies);
      const payload = Buffer.from(await upstream.arrayBuffer());
      response.send(payload);
    } catch (error) { next(error); }
  });
  return router;
};
