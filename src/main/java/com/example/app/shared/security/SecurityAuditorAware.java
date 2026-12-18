package com.example.app.shared.security;

import java.util.Optional;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Capa: shared.security. Le dice a la auditoría de Spring Data quién está guardando, para llenar
 * created_by y updated_by (ver shared.entity.AuditedEntity).
 *
 * Devuelve el nombre de la autenticación: el id del usuario, o system dentro de RunAs.system.
 * Sin usuario devuelve Optional.empty(), nunca null (con null, Spring Data falla con un
 * NullPointerException). Las columnas son NOT NULL, así que guardar sin usuario falla en la base
 * de datos, y eso está bien: toda escritura tiene un responsable.
 */
public class SecurityAuditorAware implements AuditorAware<String> {

    @Override
    public Optional<String> getCurrentAuditor() {
        return currentName();
    }

    /** El nombre del usuario autenticado; vacío si no hay nadie o es el usuario anónimo. */
    static Optional<String> currentName() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        return Optional.of(authentication.getName());
    }
}
