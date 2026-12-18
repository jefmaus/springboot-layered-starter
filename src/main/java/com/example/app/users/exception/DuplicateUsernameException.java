package com.example.app.users.exception;

import com.example.app.shared.exception.ConflictException;

/**
 * Capa: exception (Java puro). Ya hay un usuario con ese nombre de usuario (409).
 *
 * La lanza JpaUserRepository cuando la base de datos rechaza el alta por la restricción
 * única: dos altas con el mismo nombre que llegan a la vez no pueden pasar las dos.
 */
public class DuplicateUsernameException extends ConflictException {

    public DuplicateUsernameException(String username, Throwable cause) {
        super("Ya existe un usuario con el nombre " + username, cause);
    }

    @Override
    public String title() {
        return "El usuario ya existe";
    }
}
