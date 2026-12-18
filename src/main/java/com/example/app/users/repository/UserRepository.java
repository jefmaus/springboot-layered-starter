package com.example.app.users.repository;

import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.users.model.User;
import com.example.app.users.model.UserId;
import com.example.app.users.model.UserSummary;
import com.example.app.users.model.UserSummaryFilter;
import java.util.Optional;

/**
 * Capa: repository. El contrato con la base de datos de los usuarios, en Java puro. La
 * implementación es repository.jpa.JpaUserRepository. Ver OrderRepository.
 */
public interface UserRepository {

    Optional<User> findById(UserId id);

    /** El usuario con ese nombre. Se busca en el login y en cada petición: la columna es única. */
    Optional<User> findByUsername(String username);

    /**
     * Una página de usuarios con sus roles.
     *
     * Orden por defecto: createdAt descendente. Campos por los que se puede ordenar:
     * createdAt, email y username.
     *
     * Lanza InvalidRequestException si se pide ordenar por otro campo
     */
    PageResult<UserSummary> findSummaries(UserSummaryFilter filter, PageQuery page);

    /**
     * Crea o actualiza el usuario.
     *
     * Lanza DuplicateUsernameException si ya hay otro usuario con ese nombre
     * Lanza ConcurrentUpdateException si otra petición lo cambió
     *   desde que se leyó
     */
    void save(User user);
}
