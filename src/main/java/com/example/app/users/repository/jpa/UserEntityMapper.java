package com.example.app.users.repository.jpa;

import com.example.app.shared.model.Role;
import com.example.app.users.entity.UserEntity;
import com.example.app.users.model.User;
import com.example.app.users.model.UserId;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Capa: repository (implementación JPA). Convierte entre la fila y el model. Ver OrderEntityMapper. */
final class UserEntityMapper {

    private UserEntityMapper() {}

    static User toModel(UserEntity entity) {
        return User.restore(
                new UserId(entity.getId()),
                entity.getUsername(),
                entity.getPasswordHash(),
                entity.getEmail(),
                entity.isEnabled(),
                toRoles(entity.getRoles()),
                entity.getCreatedAt(),
                entity.getVersion());
    }

    static UserEntity toEntity(User user) {
        return new UserEntity(
                user.id().value(),
                user.username(),
                user.passwordHash(),
                user.email(),
                user.isEnabled(),
                user.roles().stream().map(Role::name).collect(Collectors.toSet()),
                user.createdAt(),
                user.version());
    }

    static Set<Role> toRoles(Set<String> names) {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        names.forEach(name -> roles.add(Role.valueOf(name)));
        return roles;
    }
}
