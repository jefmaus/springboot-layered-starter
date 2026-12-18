package com.example.app.users.repository.jpa;

import java.util.UUID;

/** Capa: repository (implementación JPA). Un rol de un usuario, para completar una página del listado. */
public record UserRoleRow(UUID userId, String role) {}
