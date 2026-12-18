package com.example.app.users.repository.jpa;

import java.time.Instant;
import java.util.UUID;

/** Capa: repository (implementación JPA). Una fila del listado, con los tipos de las columnas. */
public record UserSummaryRow(UUID id, String username, String email, boolean enabled, Instant createdAt) {}
