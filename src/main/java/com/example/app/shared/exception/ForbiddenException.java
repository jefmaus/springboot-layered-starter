package com.example.app.shared.exception;

/**
 * Capa: exception (Java puro).
 *
 * El usuario está autenticado y su rol le permite la operación, pero no sobre este
 * recurso: un CUSTOMER que pide las órdenes de otro cliente, o que intenta cancelar una orden que
 * puede ver pero no es suya. GlobalExceptionHandler la convierte en 403 Forbidden.
 *
 * La lanza el service, que es quien sabe quién pide qué. Lo que se decide solo con el rol
 * ("solo ADMIN confirma") no usa esta excepción: lo resuelve @PreAuthorize antes de entrar
 * al método (en el controller o en el service).
 *
 * Cuando revelar que el recurso existe ya es un problema (una orden ajena que el usuario ni
 * siquiera puede ver), el service lanza la NotFoundException de la funcionalidad, no esta.
 */
public class ForbiddenException extends ApplicationException {

    public ForbiddenException(String message) {
        super(message);
    }

    @Override
    public String title() {
        return "Acceso denegado";
    }
}
