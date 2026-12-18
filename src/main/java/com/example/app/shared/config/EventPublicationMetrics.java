package com.example.app.shared.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Cuántos eventos esperan en event_publication (ADR 0007), como métrica de Prometheus
 * app_events_publications{status="failed|pending"}.
 *
 *   - failed: su listener falló. FailedEventResubmissionJob los reintenta; si el
 *     número no baja, hay un aviso que no sale (un proveedor caído, un error en el listener).
 *   - pending: publicados y todavía sin completar. Lo normal es que estén en cero o cerca:
 *     se completan en milisegundos y se borran.
 *
 * La alerta mínima que conviene configurar: app_events_publications{status="failed"} > 0
 * durante 15 minutos (ADR 0008). La consulta corre en cada lectura de Prometheus (cada 15-60 s) sobre una tabla
 * que solo guarda lo pendiente. Si la base no responde, la métrica vale NaN en vez de fallar.
 */
@Component
public class EventPublicationMetrics implements MeterBinder {

    private final JdbcTemplate jdbc;

    public EventPublicationMetrics(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("app.events.publications", this, metrics -> metrics.count("status = 'FAILED'"))
                .description("Eventos cuyo listener falló y esperan un reintento")
                .tag("status", "failed")
                .register(registry);
        Gauge.builder(
                        "app.events.publications",
                        this,
                        metrics -> metrics.count("status in ('PUBLISHED', 'PROCESSING', 'RESUBMITTED')"))
                .description("Eventos publicados que todavía no se completaron")
                .tag("status", "pending")
                .register(registry);
    }

    private double count(String condition) {
        try {
            Long count = jdbc.queryForObject("select count(*) from event_publication where " + condition, Long.class);
            return count == null ? 0 : count;
        } catch (DataAccessException e) {
            return Double.NaN;
        }
    }
}
