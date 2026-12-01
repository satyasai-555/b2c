package org.welhire.b2c.shared.config;

import jakarta.servlet.DispatcherType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.welhire.b2c.shared.security.JwtAccessDeniedHandler;
import org.welhire.b2c.shared.security.JwtAuthenticationEntryPoint;
import org.welhire.b2c.shared.security.KeycloakJwtAuthenticationConverter;

@Slf4j
@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(java.util.List.of(
                "http://localhost:5173",
                "http://127.0.0.1:5173"
        ));
        configuration.setAllowedMethods(java.util.List.of(
                "GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"
        ));
        configuration.setAllowedHeaders(java.util.List.of("*"));
        configuration.setExposedHeaders(java.util.List.of("Set-Cookie"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    @Order(1)
    SecurityFilterChain authenticatedSecurityFilterChain(
            HttpSecurity http,
            KeycloakJwtAuthenticationConverter
                    keycloakJwtAuthenticationConverter,
            JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
            JwtAccessDeniedHandler jwtAccessDeniedHandler
    ) throws Exception {

        log.info("Initializing authenticated API security filter chain");

        log.debug(
                "Configuring JWT authentication and stateless session management"
        );

        SecurityFilterChain filterChain = http

                .cors(Customizer.withDefaults())

                .securityMatcher(
                        "/api/v1/interview-setups/**",
                        "/api/v1/interview",
                        "/api/v1/interview/**",
                        "/api/v1/jds/**"
                )

                .csrf(AbstractHttpConfigurer::disable)

                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .authorizeHttpRequests(authorize -> authorize
                        .anyRequest().hasRole("CANDIDATE")
                )

                .oauth2ResourceServer(oauth2 -> oauth2

                        .authenticationEntryPoint(
                                jwtAuthenticationEntryPoint
                        )

                        .accessDeniedHandler(
                                jwtAccessDeniedHandler
                        )

                        .jwt(jwt -> jwt
                                .jwtAuthenticationConverter(
                                        keycloakJwtAuthenticationConverter
                                )
                        )
                )

                .exceptionHandling(exceptions -> exceptions

                        .authenticationEntryPoint(
                                jwtAuthenticationEntryPoint
                        )

                        .accessDeniedHandler(
                                jwtAccessDeniedHandler
                        )
                )

                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)

                .build();

        log.info(
                "Authenticated API security filter chain initialized successfully"
        );

        return filterChain;
    }

    @Bean
    @Order(2)
    SecurityFilterChain guestSecurityFilterChain(
            HttpSecurity http
    ) throws Exception {

        log.info("Initializing guest API security filter chain");

        log.debug(
                "Configuring guest CV endpoints with CSRF protection"
        );

        SecurityFilterChain filterChain = http

                .cors(Customizer.withDefaults())

                .csrf(Customizer.withDefaults())

                .authorizeHttpRequests(authorize -> authorize

                        .dispatcherTypeMatchers(
                                DispatcherType.ERROR
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/csrf",
                                "/actuator/health"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/cv-uploads"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/cv-uploads/*/complete"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/cv-uploads/*/status"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/v1/cv-uploads/*/goals"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/cv-uploads/*/analysis"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/cv-uploads/*/analysis/preview"
                        ).permitAll()

                        .anyRequest().denyAll()
                )

                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)

                .build();

        log.info(
                "Guest API security filter chain initialized successfully"
        );

        return filterChain;
    }
}
