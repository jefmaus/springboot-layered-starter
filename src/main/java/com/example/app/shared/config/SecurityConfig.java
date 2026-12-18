package com.example.app.shared.config;

import com.example.app.shared.security.JwtUserAuthenticationConverter;
import com.example.app.shared.security.UserAccountProvider;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTypeValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Capa: config. Seguridad HTTP: qué rutas existen, cuáles piden token y cómo se valida el token
 * (ADR 0010 y ADR 0015).
 *
 * El API (/api/**) pide un token válido, salvo el login. Fuera del API solo responde lo que se
 * abre aquí (Actuator, las páginas de error y Swagger); el resto se niega, aunque haya token.
 * Quién puede hacer qué no se decide aquí: lo decide el @PreAuthorize de cada endpoint y de lo
 * que se llama sin pasar por HTTP (MethodSecurityConfig). Así la ruta se escribe una sola vez y el
 * permiso no se separa del método que protege. Los tokens los firma el login, en users (AuthConfig).
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            UserAccountProvider accounts,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver)
            throws Exception {
        return http
                // CSRF solo protege sesiones con cookie; aquí el token va en una cabecera.
                .csrf(AbstractHttpConfigurer::disable)
                // Usa el CorsConfigurationSource de CorsConfig.
                .cors(Customizer.withDefaults())
                // Sin sesión: cada petición trae su token.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // El login: se llega sin token, a pedir uno.
                        .requestMatchers(HttpMethod.POST, "/api/auth/login")
                        .permitAll()
                        // Actuator, solo en el puerto 8081, que nunca se publica fuera.
                        .requestMatchers(EndpointRequest.to("health", "info", "prometheus"))
                        .permitAll()
                        // Páginas de error y Swagger (en producción Swagger está apagado: 404).
                        .requestMatchers("/error", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**")
                        .permitAll()
                        // El API pide token. Qué puede hacer cada rol lo dice el @PreAuthorize de cada endpoint.
                        .requestMatchers("/api/**")
                        .authenticated()
                        // Todo lo demás se niega, aunque haya token: fuera del API solo responde lo de arriba.
                        .anyRequest()
                        .denyAll())
                // El token lo valida el jwtDecoder de abajo; el usuario y sus roles salen de la base.
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(
                                jwt -> jwt.jwtAuthenticationConverter(new JwtUserAuthenticationConverter(accounts)))
                        // 401 y 403 con el mismo formato que el resto de errores (GlobalExceptionHandler).
                        .authenticationEntryPoint(unauthorized(exceptionResolver))
                        .accessDeniedHandler((request, response, ex) ->
                                exceptionResolver.resolveException(request, response, null, ex)))
                .build();
    }

    /**
     * Valida cada token: la firma HS256 con app.security.jwt.secret, que no esté vencido, que lo
     * haya emitido esta aplicación (iss), que traiga usuario (sub) y que sea un JWT.
     */
    @Bean
    public JwtDecoder jwtDecoder(SecurityProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(
                        properties.jwt().signingKey())
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        JwtTypeValidator jwtType = new JwtTypeValidator("JWT");
        jwtType.setAllowEmpty(true);
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(List.of(
                jwtType,
                new JwtIssuerValidator(properties.jwt().issuer()),
                new JwtClaimValidator<String>(JwtClaimNames.SUB, sub -> sub != null && !sub.isBlank()))));
        return decoder;
    }

    /** 401: la cabecera WWW-Authenticate estándar y el cuerpo en el formato de GlobalExceptionHandler. */
    private static AuthenticationEntryPoint unauthorized(HandlerExceptionResolver exceptionResolver) {
        BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
        return (request, response, ex) -> {
            bearer.commence(request, response, ex);
            exceptionResolver.resolveException(request, response, null, ex);
        };
    }
}
