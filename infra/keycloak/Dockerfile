FROM quay.io/keycloak/keycloak:26.0

COPY ["node-services/Welhire-Keyclock config/Providers/keycloak-2fa-email-authenticator-26.0.0-SNAPSHOT.jar", "/opt/keycloak/providers/"]
COPY ["node-services/Welhire-Keyclock config/Themes/welhire_keycloak_theme", "/opt/keycloak/themes/welhire_keycloak_theme"]

RUN /opt/keycloak/bin/kc.sh build
