package com.example.app.shared.security;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Capa: shared.security. El usuario que hace la petición, para los services.
 *
 * Es la única clase de la aplicación que lee SecurityContextHolder; ArchitectureTest
 * lo vigila. Los services le piden el usuario a ella, nunca a Spring Security.
 *
 * Por qué es una clase y no una interfaz: tiene una sola implementación, y la interfaz solo
 * existía para que los tests unitarios del service la simularan. Mockito simula una clase igual que
 * una interfaz (@Mock CurrentUser), así que la interfaz no aportaba nada (ADR 0012).
 */
@Component
public class CurrentUser {

    /**
     * Lanza AuthenticationCredentialsNotFoundException si no hay usuario. En una petición del API
     *   siempre lo hay (pide token); si falta, es que alguien llamó al service sin autenticar (usa
     *   RunAs en tareas internas).
     */
    public AuthenticatedUser get() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return user;
        }
        throw new AuthenticationCredentialsNotFoundException("No hay un usuario autenticado en esta petición");
    }
}
