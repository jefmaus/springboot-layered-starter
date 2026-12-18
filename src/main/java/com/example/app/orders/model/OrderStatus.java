package com.example.app.orders.model;

/**
 * Capa: model (Java puro).
 *
 * Los estados de una orden y qué cambios están permitidos:
 *   PENDING ──confirm()──▶ CONFIRMED
 *      │                       │
 *      │ cancel()              │ cancel()
 *      ▼                       ▼
 *   CANCELLED ◀────────────────┘
 *
 * Esta tabla es una regla de negocio. Si viviera en el service, cada método que cambiara el
 * estado tendría que repetirla.
 */
public enum OrderStatus {

    /** Recién creada: se puede confirmar o cancelar. */
    PENDING,
    /** Confirmada pero aún no enviada: todavía se puede cancelar. */
    CONFIRMED,
    /** Cancelada: estado final. */
    CANCELLED;

    /** ¿Puede una orden en este estado pasar a target? No cambia nada, solo responde. */
    public boolean canTransitionTo(OrderStatus target) {
        return switch (this) {
            case PENDING -> target == CONFIRMED || target == CANCELLED;
            case CONFIRMED -> target == CANCELLED;
            case CANCELLED -> false;
        };
    }
}
