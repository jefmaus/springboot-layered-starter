package com.example.app.shared.security;

import java.util.Optional;

/**
 * Capa: shared.security. Un puerto: la seguridad necesita los usuarios y sus roles, pero los
 * usuarios son una funcionalidad (users) y shared no puede conocer ninguna.
 *
 * La solución es invertir la dependencia: shared define esta interfaz y
 * users.service.UserAccountService la implementa. Spring une las dos piezas al arrancar.
 *
 *   shared.security.JwtUserAuthenticationConverter ──usa──▶ UserAccountProvider (esta interfaz)
 *                                                                ▲
 *                                                                │ implementa
 *                                                users.service.UserAccountService
 *
 * Otra funcionalidad que necesite "el usuario con este nombre" (los datos de ejemplo de
 * orders, por ejemplo) también usa este puerto, y así no depende de users.
 */
public interface UserAccountProvider {

    /**
     * El usuario con ese nombre, con sus roles y si está habilitado.
     *
     * username: el nombre de usuario: el sub de los tokens que emite la aplicación
     */
    Optional<UserAccount> findByUsername(String username);
}
