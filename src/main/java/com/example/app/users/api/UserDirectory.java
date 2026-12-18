package com.example.app.users.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Capa: api. Lo que otras funcionalidades pueden preguntarle a users (ADR 0007).
 *
 * Lo usa notifications para saber a qué email avisar. Lo implementa
 * users.service.UserDirectoryService, y solo lo puede llamar un ADMIN o la propia
 * aplicación (RunAs.system): devuelve datos personales.
 */
public interface UserDirectory {

    /** El contacto del usuario; vacío si no existe o si no tiene email (es opcional). */
    Optional<UserContact> findContact(UUID userId);
}
