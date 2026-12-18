package com.example.app.users.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Capa: model (Java puro). Identificador de un usuario en nuestra base de datos.
 *
 * No es el nombre de usuario (User.username(), que va en el sub del token): así,
 * si algún día se permite cambiar el nombre o se pasa a un proveedor de identidad externo, los ids
 * que usa el resto de la aplicación (el cliente de una orden, la auditoría) no cambian.
 */
public record UserId(UUID value) {

    public UserId {
        Objects.requireNonNull(value, "El id del usuario no puede ser nulo");
    }

    public static UserId newId() {
        return new UserId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
