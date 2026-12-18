package com.example.app.users.model;

import com.example.app.shared.model.Role;

/** Capa: model (Java puro). Filtros del listado de usuarios; null no filtra. */
public record UserSummaryFilter(Role role) {

    public static UserSummaryFilter none() {
        return new UserSummaryFilter(null);
    }
}
