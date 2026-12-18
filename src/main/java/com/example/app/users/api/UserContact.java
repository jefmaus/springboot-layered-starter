package com.example.app.users.api;

import java.util.Objects;
import java.util.UUID;

/**
 * Capa: api (la API pública de users, Java puro). Cómo contactar a un usuario.
 *
 * Son datos personales: no se escriben en los logs.
 */
public record UserContact(UUID userId, String email) {

    public UserContact {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(email, "email");
    }
}
