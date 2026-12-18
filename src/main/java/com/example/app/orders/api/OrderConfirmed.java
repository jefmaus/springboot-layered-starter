package com.example.app.orders.api;

import com.example.app.shared.model.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * Capa: api (evento público de orders, Java puro). Una orden pasó a CONFIRMED.
 *
 * Lo publica OrderService dentro de su transacción; Spring Modulith lo guarda en
 * event_publication y lo entrega a los listeners después del commit (ADR 0007). Lleva lo
 * que un listener necesita para no tener que volver a preguntarle a orders.
 *
 * Es un contrato: se guarda serializado en JSON con el nombre de esta clase. Renombrarla,
 * moverla o quitarle un campo rompe los eventos que estén pendientes; agregar un campo no.
 *
 * customerId: el id del usuario dueño de la orden
 */
public record OrderConfirmed(UUID orderId, UUID customerId, Money total, Instant confirmedAt) {}
