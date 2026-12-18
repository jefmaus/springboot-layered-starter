package com.example.app.users.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Capa: dto. El cuerpo de POST /api/users: un ADMIN da de alta a un usuario.
 *
 * La contraseña, de 8 a 72 caracteres: 72 es lo máximo que BCrypt tiene en cuenta (el resto lo
 * ignoraría sin avisar).
 *
 * email: opcional: solo sirve para enviarle avisos
 * roles: sus roles (["CUSTOMER"]); puede estar vacía
 */
public record CreateUserRequest(
        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "[A-Za-z0-9._@|-]{3,100}", message = "de 3 a 100 letras, números o . _ - @ |, sin espacios")
        String username,

        @NotBlank(message = "es obligatoria") @Size(min = 8, max = 72, message = "de 8 a 72 caracteres")
        String password,

        @Email(message = "no es un email válido") @Size(max = 320, message = "máximo 320 caracteres")
        String email,

        @NotNull(message = "es obligatoria (puede estar vacía)")
        List<@NotBlank(message = "no puede estar vacío") String> roles) {

    /** Sin la contraseña: un toString() puede acabar en un log. */
    @Override
    public String toString() {
        return "CreateUserRequest[username=" + username + ", roles=" + roles + ", password=***]";
    }
}
