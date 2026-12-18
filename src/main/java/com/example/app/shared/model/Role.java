package com.example.app.shared.model;

/**
 * Capa: shared.model (Java puro). Los roles de la aplicación. Un usuario puede tener varios.
 *
 *   - ADMIN: puede hacerlo todo, incluido gestionar usuarios y roles.
 *   - CUSTOMER: el cliente. Trabaja solo con lo suyo (sus órdenes).
 *   - CONSULTANT: consulta todo, no modifica nada.
 *
 * Vive en shared porque lo usan el model de users (que los asigna) y la seguridad (que los
 * convierte en ROLE_ADMIN, ROLE_CUSTOMER... para los @PreAuthorize). Se guardan en la base de
 * datos por su nombre: renombrar una constante exige una migración.
 *
 * Agregar un rol: una constante aquí y los @PreAuthorize que lo usen.
 * ArchitectureTest comprueba que todo rol escrito en un @PreAuthorize existe en
 * este enum: un error de tipeo hace fallar el build en vez de dejar a alguien sin acceso.
 */
public enum Role {
    ADMIN,
    CUSTOMER,
    CONSULTANT
}
