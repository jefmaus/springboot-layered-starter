package com.example.app.shared.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * Capa: shared.security. Convierte un token ya validado (firma, caducidad y emisor los
 * comprobó el JwtDecoder) en el usuario de la petición.
 *
 *   1. Busca en la base de datos el usuario del sub del token (su nombre de usuario). Si ya
 *      no existe, 401.
 *   2. Si está deshabilitado, 401. Se comprueba en cada petición: deshabilitar a alguien
 *      corta su acceso de inmediato, aunque su token siga vigente. Si solo se comprobara en el
 *      login, un usuario bloqueado seguiría dentro hasta que caducara su token.
 *   3. Los roles salen de la base de datos, no del token: un cambio de rol vale desde la siguiente
 *      petición. El token lleva los roles solo para que el frontend sepa qué mostrar.
 *
 * Cuesta una consulta por petición (el usuario y sus roles, por clave única). Si algún día pesa,
 * se pone una caché corta delante de UserAccountProvider, sin tocar esta clase.
 */
public class JwtUserAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserAccountProvider accounts;

    public JwtUserAuthenticationConverter(UserAccountProvider accounts) {
        this.accounts = accounts;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UserAccount account = RunAs.system(() -> accounts.findByUsername(jwt.getSubject()))
                .orElseThrow(() -> new InvalidBearerTokenException("El usuario del token no existe"));
        if (!account.enabled()) {
            throw new DisabledException("El usuario está deshabilitado");
        }
        return new UserAuthentication(account.toAuthenticatedUser());
    }
}
