package com.example.app.users.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Capa: dto. El cuerpo de POST /api/auth/login.
 *
 * Sin reglas de formato (solo que vengan): un login no le explica a nadie cómo es una contraseña
 * válida. Si el usuario o la contraseña no son correctos, la respuesta es la misma: 401.
 */
public record LoginRequest(
        @NotBlank(message = "es obligatorio") @Size(max = 100, message = "máximo 100 caracteres")
        String username,

        @NotBlank(message = "es obligatoria") @Size(max = 72, message = "máximo 72 caracteres")
        String password) {

    /** Sin la contraseña: un toString() puede acabar en un log. */
    @Override
    public String toString() {
        return "LoginRequest[username=" + username + ", password=***]";
    }
}
