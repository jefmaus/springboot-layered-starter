package com.example.app.users.exception;

import com.example.app.shared.exception.NotFoundException;
import java.util.Map;
import java.util.UUID;

/** Capa: exception (Java puro). El usuario pedido no existe → 404. */
public class UserNotFoundException extends NotFoundException {

    private final UUID userId;

    public UserNotFoundException(UUID userId) {
        super("No existe el usuario " + userId);
        this.userId = userId;
    }

    @Override
    public String title() {
        return "Usuario no encontrado";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("userId", userId);
    }
}
