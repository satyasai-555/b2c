package org.welhire.b2c.shared.security;

import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Slf4j
@Component
public class KeycloakJwtAuthenticationConverter
        implements Converter<Jwt, AbstractAuthenticationToken> {

    private final JwtAuthenticationConverter delegate;

    private final JwtGrantedAuthoritiesConverter scopeConverter =
            new JwtGrantedAuthoritiesConverter();

    private final String candidateRole;

    public KeycloakJwtAuthenticationConverter(
            @Value("${app.security.keycloak.candidate-role}")
            String candidateRole
    ) {

        if (candidateRole == null || candidateRole.isBlank()) {
            throw new IllegalArgumentException(
                    "Keycloak candidate role must be configured"
            );
        }

        this.candidateRole = candidateRole;

        this.delegate = new JwtAuthenticationConverter();

        this.delegate.setJwtGrantedAuthoritiesConverter(
                this::extractAuthorities
        );

        log.info(
                "Keycloak JWT authentication converter initialized successfully"
        );
    }

    @Override
    public AbstractAuthenticationToken convert(@NonNull Jwt jwt) {

        log.debug("Initiating Keycloak JWT authority conversion");

        AbstractAuthenticationToken authentication =
                delegate.convert(jwt);

        log.debug("Keycloak JWT authority conversion completed");

        return authentication;
    }

    private Collection<GrantedAuthority> extractAuthorities(
            Jwt jwt
    ) {

        log.debug("Extracting standard JWT scope authorities");

        Set<GrantedAuthority> authorities = new HashSet<>(scopeConverter.convert(jwt));

        log.debug(
                "Standard JWT scope authorities extracted. count={}",
                authorities.size()
        );

        log.debug("Extracting Keycloak realm roles");

        Object realmAccess = jwt.getClaims().get("realm_access");

        if (realmAccess instanceof Map<?, ?> realmAccessMap) {

            Object roles = realmAccessMap.get("roles");

            if (roles instanceof Collection<?> realmRoles) {

                if (realmRoles.contains(candidateRole)) {

                    authorities.add(
                            new SimpleGrantedAuthority(
                                    "ROLE_CANDIDATE"
                            )
                    );

                    log.debug(
                            "Keycloak candidate role mapped successfully"
                    );

                } else {

                    log.debug(
                            "Required candidate role is absent from JWT"
                    );
                }

            } else {

                log.debug(
                        "Keycloak realm roles are missing or invalid"
                );
            }

        } else {

            log.debug(
                    "Keycloak realm_access claim is missing or invalid"
            );
        }

        log.debug(
                "JWT authority extraction completed. " +
                        "authorityCount={}, candidateAuthorityPresent={}",
                authorities.size(),
                authorities.contains(
                        new SimpleGrantedAuthority("ROLE_CANDIDATE")
                )
        );

        return authorities;
    }
}