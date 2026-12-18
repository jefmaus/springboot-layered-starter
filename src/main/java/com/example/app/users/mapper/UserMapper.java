package com.example.app.users.mapper;

import com.example.app.shared.exception.InvalidRequestException;
import com.example.app.shared.model.Role;
import com.example.app.users.dto.UserResponse;
import com.example.app.users.model.User;
import com.example.app.users.model.UserSummary;
import com.example.app.users.model.UserSummaryFilter;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Capa: mapper. Traduce entre los DTO y el model (incluidas sus vistas *Summary). Ver OrderMapper. */
public final class UserMapper {

    private UserMapper() {}

    public static UserResponse toResponse(User user) {
        return new UserResponse(
                user.id().toString(),
                user.username(),
                user.email(),
                user.isEnabled(),
                names(user.roles()),
                user.createdAt());
    }

    public static UserResponse toResponse(UserSummary summary) {
        return new UserResponse(
                summary.id().toString(),
                summary.username(),
                summary.email(),
                summary.enabled(),
                names(summary.roles()),
                summary.createdAt());
    }

    /** Lanza InvalidRequestException si algún nombre no es un rol (400, no 500) */
    public static Set<Role> toRoles(List<String> names) {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        names.forEach(name -> roles.add(toRole("roles", name)));
        return roles;
    }

    /** ?role=CONSULTANT; null o vacío = sin filtro. */
    public static UserSummaryFilter toSummaryFilter(String role) {
        return role == null || role.isBlank() ? UserSummaryFilter.none() : new UserSummaryFilter(toRole("role", role));
    }

    private static Role toRole(String field, String name) {
        try {
            return Role.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            String allowed = Arrays.stream(Role.values()).map(Enum::name).collect(Collectors.joining(", "));
            throw new InvalidRequestException(field, "valores permitidos: " + allowed);
        }
    }

    private static List<String> names(Set<Role> roles) {
        return roles.stream().map(Role::name).sorted().toList();
    }
}
