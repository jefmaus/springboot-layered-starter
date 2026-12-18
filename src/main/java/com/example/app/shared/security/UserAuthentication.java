package com.example.app.shared.security;

import com.example.app.shared.model.Role;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Capa: shared.security. La autenticación que queda en el contexto de seguridad cuando el token
 * es válido: el principal es un AuthenticatedUser y las authorities son sus roles con el
 * prefijo ROLE_ (hasRole('ADMIN') busca ROLE_ADMIN).
 *
 * No guarda credenciales: getCredentials() devuelve null. El token ya cumplió su función al
 * validarse, y guardarlo (o una contraseña) solo dejaría un secreto más en memoria.
 */
public final class UserAuthentication extends AbstractAuthenticationToken {

    private final AuthenticatedUser user;

    public UserAuthentication(AuthenticatedUser user) {
        super(user.roles().stream()
                .map(Role::name)
                .sorted()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList());
        this.user = user;
        setAuthenticated(true);
    }

    @Override
    public AuthenticatedUser getPrincipal() {
        return user;
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    /** Lo que Spring Security y la auditoría usan como nombre: el id del usuario, o system. */
    @Override
    public String getName() {
        return user.auditName();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof UserAuthentication other && user.equals(other.user) && super.equals(o);
    }

    @Override
    public int hashCode() {
        return 31 * super.hashCode() + user.hashCode();
    }
}
