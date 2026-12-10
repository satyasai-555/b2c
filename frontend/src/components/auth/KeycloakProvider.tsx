import { createContext, useContext, useEffect, useState } from "react";
import { initKeycloak, keycloak, keycloakEnabled, login, logout } from "../../services/keycloak";
import { setAccessTokenProvider } from "../../services/candidateApi";

type AuthContextValue = {
    ready: boolean;
    authenticated: boolean;
    token?: string;
    subject?: string;
    login: () => Promise<void>;
    logout: () => Promise<void>;
};
const AuthContext = createContext<AuthContextValue>({ ready: false, authenticated: false, login, logout });

export function KeycloakProvider({ children }: { children: React.ReactNode }) {
    const [ready, setReady] = useState(false);
    const [usable, setUsable] = useState(false);
    const [, refresh] = useState(0);
    useEffect(() => {
        if (!keycloakEnabled) {
            setAccessTokenProvider(() => undefined);
            setReady(true);
            return;
        }
        let mounted = true;
        const sync = () => {
            if (!mounted) return;
            setUsable(Boolean(keycloak.authenticated && keycloak.token && keycloak.tokenParsed?.sub));
            refresh(n => n + 1);
        };
        const invalidate = () => { if (mounted) { setUsable(false); refresh(n => n + 1); } };
        const refreshFailed = () => {
            // A transient refresh failure does not revoke an unexpired access
            // token. Expired/cleared tokens still require authentication.
            if (keycloak.authenticated && keycloak.token && !keycloak.isTokenExpired(0)) sync();
            else invalidate();
        };
        const refreshToken = () => {
            if (!mounted || !keycloak.authenticated) return;
            void keycloak.updateToken(30)
                .then(() => { if (mounted) sync(); })
                .catch(() => { if (mounted) refreshFailed(); });
        };
        // The provider is the sole owner of these SDK lifecycle callbacks.
        keycloak.onAuthSuccess = sync;
        keycloak.onAuthRefreshSuccess = sync;
        keycloak.onAuthLogout = invalidate;
        keycloak.onAuthError = invalidate;
        keycloak.onAuthRefreshError = refreshFailed;
        // An expired access token is expected. Refresh it first; only a
        // failed refresh means that the Keycloak session is no longer valid.
        keycloak.onTokenExpired = refreshToken;
        setAccessTokenProvider(() => keycloak.token);
        void initKeycloak().then(sync).catch(invalidate).finally(() => { if (mounted) setReady(true); });
        const timer = window.setInterval(() => {
            if (!keycloak.authenticated) { invalidate(); return; }
            void keycloak.updateToken(30).then(sync).catch(refreshFailed);
        }, 20_000);
        return () => {
            mounted = false;
            window.clearInterval(timer);
            keycloak.onAuthSuccess = undefined;
            keycloak.onAuthRefreshSuccess = undefined;
            keycloak.onAuthLogout = undefined;
            keycloak.onAuthError = undefined;
            keycloak.onAuthRefreshError = undefined;
            keycloak.onTokenExpired = undefined;
        };
    }, []);
    const authenticated = keycloakEnabled && usable && Boolean(keycloak.authenticated && keycloak.token && keycloak.tokenParsed?.sub);
    return <AuthContext.Provider value={{
        ready, authenticated,
        token: authenticated ? keycloak.token : undefined,
        subject: authenticated ? keycloak.tokenParsed?.sub : undefined,
        login: async () => { if (!keycloakEnabled) throw new Error("Keycloak is disabled"); await login(); },
        logout: async () => { if (keycloakEnabled) { setUsable(false); await logout(); } },
    }}>{children}</AuthContext.Provider>;
}
export const useKeycloak = () => useContext(AuthContext);
