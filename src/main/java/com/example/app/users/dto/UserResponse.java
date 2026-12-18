package com.example.app.users.dto;

import java.time.Instant;
import java.util.List;

/**
 * Capa: dto. Un usuario tal como lo devuelve el API, en el detalle y en el listado (muestran lo
 * mismo, así que comparten DTO). Los roles van ordenados alfabéticamente.
 */
public record UserResponse(
        String id, String username, String email, boolean enabled, List<String> roles, Instant createdAt) {}
