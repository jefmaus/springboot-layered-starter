package com.example.app.orders.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Capa: config. Propiedades app.orders.*.
 *
 * Con @ConfigurationProperties("app.orders"), Spring Boot crea este record con los valores
 * de application.yml: a cada campo le asigna la propiedad que se llama como el prefijo más el
 * nombre del campo. Por ejemplo, expiration.batchSize toma
 * app.orders.expiration.batch-size. Los nombres no tienen que ser idénticos, pero sí
 * equivalentes: Spring da por iguales batchSize y batch-size (relaxed binding). Si se
 * renombra un campo, hay que renombrar también la propiedad en el YAML. Application lo registra
 * con @ConfigurationPropertiesScan, y @Validated hace que la aplicación no arranque si un valor
 * no cumple sus anotaciones.
 *
 * Las propiedades enabled del YAML (app.orders.expiration.enabled y app.orders.demo-data.enabled)
 * no tienen campo en este record a propósito: las lee el @ConditionalOnBooleanProperty de
 * OrderExpirationJob y de OrderDemoDataLoader. Si valen false, Spring no crea esas clases.
 *
 * expiration: la caducidad de las órdenes que nadie confirma
 */
@Validated
@ConfigurationProperties("app.orders")
public record OrderProperties(@Valid @NotNull Expiration expiration) {

    /**
     * pendingTtl: cuánto puede estar una orden PENDING antes de cancelarse sola
     * interval: cada cuánto se buscan órdenes caducadas (OrderExpirationJob)
     * batchSize: cuántas órdenes se procesan como mucho en cada pasada (el resto, en la siguiente)
     */
    public record Expiration(
            @NotNull Duration pendingTtl,
            @NotNull Duration interval,
            @Min(1) @Max(10_000) int batchSize) {}
}
