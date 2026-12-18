package com.example.app.shared.security;

import com.example.app.shared.model.Role;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Capa: shared.security. Quién hace la petición: el principal de Spring Security.
 *
 * Lo arma JwtUserAuthenticationConverter a partir del token y de nuestra base de datos,
 * y los services lo leen con CurrentUser. El resto de la aplicación usa su id: el
 * nombre de usuario solo sirve para iniciar sesión.
 *
 * No lleva el token ni ninguna credencial: lo que no se guarda no se filtra.
 *
 * id: el id del usuario en nuestra base de datos
 * username: su nombre de usuario (el sub del token)
 * roles: sus roles; puede estar vacío
 */
public record AuthenticatedUser(UUID id, String username, Set<Role> roles) {

    /**
     * La propia aplicación: datos de ejemplo, tareas programadas, la búsqueda del usuario de cada token.
     * Tiene el rol ADMIN y en la auditoría aparece como system. Se usa con RunAs.system.
     */
    public static final AuthenticatedUser SYSTEM = new AuthenticatedUser(new UUID(0, 0), "system", Set.of(Role.ADMIN));

    public AuthenticatedUser {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(username, "username");
        roles = roles.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(roles));
    }

    public boolean hasRole(Role role) {
        return roles.contains(role);
    }

    public boolean hasAnyRole(Role... candidates) {
        for (Role role : candidates) {
            if (roles.contains(role)) {
                return true;
            }
        }
        return false;
    }

    public boolean isSystem() {
        return this.equals(SYSTEM);
    }

    /** Lo que se escribe en created_by y updated_by: el id del usuario, o system. */
    public String auditName() {
        return isSystem() ? SYSTEM.username() : id.toString();
    }
}
