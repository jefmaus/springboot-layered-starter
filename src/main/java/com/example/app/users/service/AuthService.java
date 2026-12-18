package com.example.app.users.service;

import com.example.app.shared.config.SecurityProperties;
import com.example.app.shared.model.Role;
import com.example.app.shared.security.SecurityEvents;
import com.example.app.users.dto.LoginRequest;
import com.example.app.users.dto.TokenResponse;
import com.example.app.users.model.User;
import com.example.app.users.repository.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Capa: service. El login: usuario y contraseña a cambio de un token (JWT).
 *
 *   1. El AuthenticationManager (users.config.AuthConfig) comprueba la contraseña
 *      contra su hash BCrypt. Si no coincide, el usuario no existe o está deshabilitado, lanza una
 *      AuthenticationException, que GlobalExceptionHandler convierte en 401.
 *   2. Si es correcta, firma un JWT (HMAC-SHA256, con la clave de app.security.jwt.secret).
 *      SecurityConfig lo valida en cada petición con la misma clave.
 *
 * Lo que lleva el token:
 *   - iss: el emisor (app.security.jwt.issuer). Se exige al validarlo.
 *   - sub: el nombre de usuario. Con él se busca al usuario en cada petición.
 *   - iat y exp: cuándo se emitió y cuándo caduca (app.security.jwt.ttl).
 *   - jti: un id único del token, para poder rastrearlo.
 *   - uid y roles: el id del usuario y sus roles, solo informativos para el
 *     frontend (qué menús mostrar). El servidor no se fía de ellos: lee los roles de la base de
 *     datos en cada petición, así un cambio de rol vale de inmediato.
 *
 * Nunca lleva la contraseña ni datos personales: un JWT se puede leer sin la clave (está
 * firmado, no cifrado).
 *
 * Por qué firma el token aquí y no detrás de una interfaz: solo hay una forma de emitir
 * tokens (JWT) y solo la usa el login. Una interfaz con una única implementación no aporta nada:
 * es una clase más que leer. Si algún día hiciera falta otro formato de token, ese sería el momento
 * de extraer la interfaz (ADR 0012).
 *
 * El token va en el cuerpo de la respuesta, con su caducidad (expiresIn), como en OAuth2, y no en
 * una cabecera.
 *
 * No limita los intentos fallidos: en producción eso lo hace el balanceador o el API gateway
 * (ver ADR 0010).
 */
@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final JwtEncoder jwtEncoder;
    private final SecurityProperties.Jwt jwt;

    public AuthService(
            AuthenticationManager authenticationManager,
            UserRepository userRepository,
            JwtEncoder jwtEncoder,
            SecurityProperties securityProperties) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.jwtEncoder = jwtEncoder;
        this.jwt = securityProperties.jwt();
    }

    /**
     * permitAll(): quien inicia sesión todavía no está autenticado.
     *
     * Lanza AuthenticationException si el usuario o la contraseña
     *   no son correctos, o el usuario está deshabilitado (401)
     */
    public TokenResponse login(LoginRequest request) {
        Authentication authenticated = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.username(), request.password()));
        User user = userRepository.findByUsername(authenticated.getName()).orElseThrow();
        String token = sign(user);
        SecurityEvents.loggedIn(user.id().value());
        return new TokenResponse(token, "Bearer", jwt.ttl().toSeconds());
    }

    private String sign(User user) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwt.issuer())
                .subject(user.username())
                .issuedAt(now)
                .expiresAt(now.plus(jwt.ttl()))
                .id(UUID.randomUUID().toString())
                .claim("uid", user.id().value().toString())
                .claim("roles", user.roles().stream().map(Role::name).sorted().toList())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
