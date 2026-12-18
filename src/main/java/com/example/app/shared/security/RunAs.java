package com.example.app.shared.security;

import java.util.function.Supplier;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Capa: shared.security. Ejecuta código con un usuario concreto en el contexto de seguridad.
 *
 * Lo que no nace de una petición HTTP (datos de ejemplo, tareas programadas, listeners) no tiene
 * usuario, y sin él fallan el @PreAuthorize de los métodos internos, CurrentUser y la auditoría
 * (created_by). Por eso dice explícitamente en nombre de quién se ejecuta:
 *   RunAs.system(orderService::expirePendingOrders);           // la propia aplicación (ADMIN, auditoría "system")
 *   RunAs.user(ana, () -> orderService.createOrder(request)); // como si lo hiciera ana
 *
 * Al terminar deja el contexto como estaba, aunque el código lance una excepción. El contexto
 * de seguridad vive en el hilo actual: un CompletableFuture u otro hilo no lo heredan, y
 * dentro de ellos hay que volver a usar RunAs.
 */
public final class RunAs {

    private RunAs() {}

    public static <T> T system(Supplier<T> action) {
        return user(AuthenticatedUser.SYSTEM, action);
    }

    public static void system(Runnable action) {
        user(AuthenticatedUser.SYSTEM, action);
    }

    public static void user(AuthenticatedUser user, Runnable action) {
        user(user, () -> {
            action.run();
            return null;
        });
    }

    public static <T> T user(AuthenticatedUser user, Supplier<T> action) {
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UserAuthentication(user));
        SecurityContextHolder.setContext(context);
        try {
            return action.get();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }
}
