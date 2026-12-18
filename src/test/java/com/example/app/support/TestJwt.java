package com.example.app.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.example.app.shared.model.Role;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.context.support.WebApplicationContextUtils;

/**
 * Los tokens de los tests: firmados de verdad (HMAC-SHA256) con la clave de los tests, y validados
 * por el JwtDecoder de producción (SecurityConfig). Así un test de seguridad prueba la
 * cadena completa: cabecera → firma → caducidad y emisor → usuario en la base de datos → roles.
 *
 * Se usa con @Import(TestJwt.class); IntegrationTest ya lo incluye.
 *
 *   mockMvc.perform(get("/api/orders").with(TestJwt.as("test|ana")))         // un usuario cualquiera
 *   mockMvc.perform(post("/api/orders/{id}/confirm", id).with(TestJwt.as(TestJwt.ADMIN)))
 *   mockMvc.perform(get("/api/orders").with(TestJwt.bearer(TestJwt.expiredToken("test|ana"))))
 *
 * En un IntegrationTest, as da de alta al usuario si todavía no existe
 * (TestUsers): CUSTOMER, o ADMIN si es ADMIN. Como la base de los tests es
 * compartida, usa un nombre único por test (newUsername) salvo que quieras compartir el
 * usuario. Los tokens no pasan por el login; el login tiene sus propios tests.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestJwt {

    /** La clave y el emisor de los tests (en producción, app.security.jwt.*). */
    public static final String SECRET = "test-only-secret-0123456789-0123456789";

    public static final String ISSUER = "test-issuer";

    /** El administrador de los tests: TestUsers lo da de alta con el rol ADMIN. */
    public static final String ADMIN = "test|admin";

    private static final String ANOTHER_SECRET = "another-secret-0123456789-0123456789";

    /** La clave y el emisor que en producción llegan por variables de entorno. */
    @Bean
    DynamicPropertyRegistrar securityProperties() {
        return registry -> {
            registry.add("app.security.jwt.secret", () -> SECRET);
            registry.add("app.security.jwt.issuer", () -> ISSUER);
        };
    }

    // ───────────────────────────── tokens ─────────────────────────────

    /** Un nombre de usuario que ningún otro test usa, como test|ana-1f3c... */
    public static String newUsername(String name) {
        return "test|" + name + "-" + UUID.randomUUID();
    }

    /**
     * Authorization: Bearer <token válido para ese usuario>. En un IntegrationTest, si
     * el usuario no existe, lo da de alta antes (TestUsers).
     */
    public static RequestPostProcessor as(String username) {
        return request -> {
            WebApplicationContextUtils.getRequiredWebApplicationContext(request.getServletContext())
                    .getBeanProvider(TestUsers.class)
                    .ifAvailable(users -> users.ensure(username));
            request.addHeader("Authorization", "Bearer " + token(username));
            return request;
        };
    }

    /**
     * Un usuario autenticado con esos roles, sin token ni base de datos: para los tests de
     * controller, donde el service es un mock y solo importan los @PreAuthorize de cada ruta.
     */
    public static RequestPostProcessor withRoles(Role... roles) {
        return jwt().authorities(Arrays.stream(roles)
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role.name()))
                .toArray(GrantedAuthority[]::new));
    }

    public static RequestPostProcessor bearer(String token) {
        return request -> {
            request.addHeader("Authorization", "Bearer " + token);
            return request;
        };
    }

    public static String token(String username) {
        return sign(SECRET, claims(username).build());
    }

    public static String expiredToken(String username) {
        Instant past = Instant.now().minus(10, ChronoUnit.MINUTES);
        return sign(
                SECRET,
                claims(username)
                        .issuedAt(past)
                        .expiresAt(past.plus(5, ChronoUnit.MINUTES))
                        .build());
    }

    public static String tokenFromAnotherIssuer(String username) {
        return sign(SECRET, claims(username).issuer("otro-emisor").build());
    }

    public static String tokenSignedWithAnotherKey(String username) {
        return sign(ANOTHER_SECRET, claims(username).build());
    }

    /** Las claims de un token válido, para cambiar alguna antes de firmarlo. */
    public static JwtClaimsSet.Builder claims(String username) {
        Instant now = Instant.now();
        return JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(username)
                .issuedAt(now)
                .expiresAt(now.plus(5, ChronoUnit.MINUTES));
    }

    public static String sign(JwtClaimsSet claims) {
        return sign(SECRET, claims);
    }

    private static String sign(String secret, JwtClaimsSet claims) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
