import Keycloak from "keycloak-js";

export const keycloakEnabled =
    import.meta.env.VITE_KEYCLOAK_ENABLED !== "false";

export const keycloak = new Keycloak({
  url: import.meta.env.VITE_KEYCLOAK_URL ?? "http://localhost:9095",
  realm: import.meta.env.VITE_KEYCLOAK_REALM ?? "welhire",
  clientId: import.meta.env.VITE_KEYCLOAK_CLIENT_ID ?? "welhire-web",
});

let initialized: Promise<boolean> | undefined;
export function initKeycloak() {
  initialized ??= keycloak.init({
    onLoad: "check-sso",
    pkceMethod: "S256",
    checkLoginIframe: false,
  });
  return initialized;
}

export async function getValidAccessToken(): Promise<string> {

  if (!keycloakEnabled) {
    throw new Error("Keycloak authentication is disabled");
  }

  await initKeycloak();

  if (!keycloak.authenticated) {
    throw new Error("Authentication is required");
  }

  try {
    await keycloak.updateToken(30);
  } catch {
    if (!keycloak.authenticated || !keycloak.token || keycloak.isTokenExpired(0)) {
      throw new Error("Unable to refresh access token. Please sign in again.");
    }
  }

  if (!keycloak.authenticated || !keycloak.token) {
    throw new Error("Valid access token is unavailable");
  }

  return keycloak.token;
}
export async function login(loginHint?: string) { await initKeycloak(); return keycloak.login(loginHint ? { loginHint } : undefined); }
export async function logout() { await keycloak.logout({ redirectUri: window.location.origin }); }
