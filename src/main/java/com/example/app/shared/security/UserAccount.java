package com.example.app.shared.security;

import com.example.app.shared.model.Role;
import java.util.Set;
import java.util.UUID;

/**
 * Capa: shared.security. Lo que la seguridad necesita saber de un usuario guardado: quién es, qué
 * roles tiene y si puede entrar. Lo devuelve UserAccountProvider.
 *
 * enabled no pasa a AuthenticatedUser: un usuario deshabilitado nunca llega a
 * estar autenticado (JwtUserAuthenticationConverter lo rechaza con 401).
 */
public record UserAccount(UUID id, String username, Set<Role> roles, boolean enabled) {

    public AuthenticatedUser toAuthenticatedUser() {
        return new AuthenticatedUser(id, username, roles);
    }
}
