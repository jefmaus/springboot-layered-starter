package com.example.app.shared.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Capa: entity. Las columnas de auditoría que comparten las tablas: quién creó la fila, y quién y
 * cuándo la cambió por última vez. Una entity las obtiene heredando de esta clase.
 *
 * Las llena Spring Data JPA al guardar (AuditingEntityListener); nadie las toca a mano. El
 * "quién" sale de shared.security.SecurityAuditorAware: el id del usuario de la petición, o
 * system. El "cuándo se creó" no está aquí porque es un dato del negocio que ya tiene cada
 * model (Order.createdAt).
 *
 * El model no sabe nada de esto: la auditoría es un detalle de la persistencia.
 *
 * updatable = false en created_by es imprescindible. Los mappers crean una
 * entity nueva en cada guardado, sin estos campos, y JPA la fusiona con la fila (merge):
 * sin esa marca, el UPDATE pondría created_by a null. Por la misma razón, cada
 * guardado de una fila existente vuelve a llenar updated_by y updated_at.
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class AuditedEntity {

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false, length = 64)
    private String createdBy;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false, length = 64)
    private String updatedBy;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public String getCreatedBy() {
        return createdBy;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
