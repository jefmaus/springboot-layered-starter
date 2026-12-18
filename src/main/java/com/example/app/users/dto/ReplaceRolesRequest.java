package com.example.app.users.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Capa: dto. El JSON de PUT /api/users/{id}/roles: los roles que tendrá el usuario,
 * reemplazando a los que tenía. Una lista vacía le quita todos.
 *
 * Que cada nombre sea un rol que existe lo comprueba UserMapper (400 con los valores
 * permitidos).
 */
public record ReplaceRolesRequest(
        @NotNull(message = "es obligatorio") List<@NotBlank(message = "no puede estar vacío") String> roles) {}
