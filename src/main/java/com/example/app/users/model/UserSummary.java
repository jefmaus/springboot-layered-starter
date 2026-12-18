package com.example.app.users.model;

import com.example.app.shared.model.Role;
import java.time.Instant;
import java.util.Set;

/**
 * Capa: model (Java puro), vista de solo lectura. Una fila del listado de usuarios. Se lee con una proyección (más una
 * consulta para los roles de la página), sin reconstruir cada User.
 */
public record UserSummary(
        UserId id, String username, String email, boolean enabled, Set<Role> roles, Instant createdAt) {}
