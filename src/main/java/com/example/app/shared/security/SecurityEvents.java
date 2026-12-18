package com.example.app.shared.security;

import com.example.app.shared.model.Role;
import java.util.Collection;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Capa: shared.security. El registro de los eventos de seguridad: inicios de sesión, altas de
 * usuarios, cambios de roles, bloqueos y accesos rechazados.
 *
 * Todos van al logger security.audit, una línea por evento con pares clave=valor:
 *   event=ROLES_CHANGED actor=6c0e… user=91af… from=[CUSTOMER] to=[CONSULTANT]
 *   event=ACCESS_DENIED actor=91af… request="POST /api/orders/…/confirm" reason="Access Denied"
 *
 * Así se pueden filtrar y enviar aparte (a un SIEM, por ejemplo) sin tocar el código.
 *
 * Nunca se registran tokens, cabeceras Authorization, contraseñas ni emails. Los usuarios se
 * identifican por su id y, al darse de alta, por su nombre de usuario.
 *
 * Los cambios (altas, roles, bloqueos) se escriben después del commit si hay una transacción
 * abierta: el registro no puede decir que algo cambió si al final no se guardó. Así el service solo
 * llama al método, dentro de su @Transactional, sin preocuparse de cuándo se escribe.
 */
public final class SecurityEvents {

    private static final Logger log = LoggerFactory.getLogger("security.audit");

    private SecurityEvents() {}

    /** Un usuario inició sesión y recibió un token. */
    public static void loggedIn(UUID userId) {
        log.info("event=LOGIN user={}", userId);
    }

    public static void userCreated(UUID userId, String username, Collection<Role> roles) {
        afterCommit(
                "event=USER_CREATED actor={} user={} username=\"{}\" roles={}",
                actor(),
                userId,
                username,
                sorted(roles));
    }

    public static void rolesChanged(UUID userId, Collection<Role> from, Collection<Role> to) {
        afterCommit("event=ROLES_CHANGED actor={} user={} from={} to={}", actor(), userId, sorted(from), sorted(to));
    }

    public static void userDisabled(UUID userId) {
        afterCommit("event=USER_DISABLED actor={} user={}", actor(), userId);
    }

    public static void userEnabled(UUID userId) {
        afterCommit("event=USER_ENABLED actor={} user={}", actor(), userId);
    }

    /** Un usuario autenticado intentó algo que su rol o el recurso no le permiten (403). */
    public static void accessDenied(String method, String path, String reason) {
        log.warn("event=ACCESS_DENIED actor={} request=\"{} {}\" reason=\"{}\"", actor(), method, path, reason);
    }

    /** Un login fallido, o un token inválido, caducado, de otro emisor o de un usuario deshabilitado (401). */
    public static void authenticationFailed(String method, String path, String reason) {
        log.warn("event=AUTHENTICATION_FAILED request=\"{} {}\" reason=\"{}\"", method, path, reason);
    }

    /**
     * Escribe la línea cuando la transacción abierta termina bien; si se revierte, no la escribe.
     * Sin transacción, la escribe en el momento. Los valores se toman ya, no al final.
     */
    private static void afterCommit(String format, Object... args) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            log.info(format, args);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                log.info(format, args);
            }
        });
    }

    /** Quién hace la petición: el id del usuario, system o anonymous. */
    private static String actor() {
        return SecurityAuditorAware.currentName().orElse("anonymous");
    }

    private static String sorted(Collection<Role> roles) {
        return roles.stream().map(Role::name).sorted().toList().toString();
    }
}
