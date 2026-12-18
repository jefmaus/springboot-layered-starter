package com.example.app.users.repository.jpa;

import com.example.app.shared.exception.ConcurrentUpdateException;
import com.example.app.shared.model.Role;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.pagination.SortOrder;
import com.example.app.shared.repository.jpa.JpaPaging;
import com.example.app.users.exception.DuplicateUsernameException;
import com.example.app.users.model.User;
import com.example.app.users.model.UserId;
import com.example.app.users.model.UserSummary;
import com.example.app.users.model.UserSummaryFilter;
import com.example.app.users.repository.UserRepository;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

/** Capa: repository (implementación JPA de UserRepository). Ver JpaOrderRepository. */
@Repository
public class JpaUserRepository implements UserRepository {

    /** Nombre en el API → propiedad de UserEntity. */
    private static final Map<String, String> SORTABLE_FIELDS = Map.of(
            "createdAt", "createdAt",
            "email", "email",
            "username", "username");

    /** Sin sort: el más nuevo primero. */
    private static final List<SortOrder> DEFAULT_SORT = List.of(SortOrder.desc("createdAt"));

    private final SpringDataUserRepository jpa;

    public JpaUserRepository(SpringDataUserRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<User> findById(UserId id) {
        return jpa.findById(id.value()).map(UserEntityMapper::toModel);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return jpa.findByUsername(username).map(UserEntityMapper::toModel);
    }

    @Override
    public PageResult<UserSummary> findSummaries(UserSummaryFilter filter, PageQuery page) {
        Pageable pageable = JpaPaging.toPageable(page, SORTABLE_FIELDS, DEFAULT_SORT);
        String role = filter.role() == null ? null : filter.role().name();
        Page<UserSummaryRow> rows = jpa.findSummaries(role, pageable);
        Map<UUID, Set<String>> roles = rolesOf(rows.getContent());
        return JpaPaging.toPageResult(rows, page, row -> toSummary(row, roles.getOrDefault(row.id(), Set.of())));
    }

    private Map<UUID, Set<String>> rolesOf(List<UserSummaryRow> rows) {
        Map<UUID, Set<String>> roles = new HashMap<>();
        if (rows.isEmpty()) {
            return roles;
        }
        for (UserRoleRow row :
                jpa.findRoles(rows.stream().map(UserSummaryRow::id).toList())) {
            roles.computeIfAbsent(row.userId(), id -> new HashSet<>()).add(row.role());
        }
        return roles;
    }

    private static UserSummary toSummary(UserSummaryRow row, Set<String> roles) {
        Set<Role> typed = UserEntityMapper.toRoles(roles);
        return new UserSummary(
                new UserId(row.id()), row.username(), row.email(), row.enabled(), typed, row.createdAt());
    }

    @Override
    public void save(User user) {
        try {
            jpa.saveAndFlush(UserEntityMapper.toEntity(user));
        } catch (OptimisticLockingFailureException ex) {
            throw new ConcurrentUpdateException("user", user.id().value(), ex);
        } catch (DataIntegrityViolationException ex) {
            // La única restricción que un usuario válido puede romper es la del nombre de usuario único.
            throw new DuplicateUsernameException(user.username(), ex);
        }
    }
}
