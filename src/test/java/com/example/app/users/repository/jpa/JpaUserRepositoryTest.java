package com.example.app.users.repository.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.shared.exception.ConcurrentUpdateException;
import com.example.app.shared.exception.InvalidRequestException;
import com.example.app.shared.model.Role;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.pagination.SortOrder;
import com.example.app.shared.repository.jpa.JpaAuditingConfig;
import com.example.app.shared.security.AuthenticatedUser;
import com.example.app.shared.security.RunAs;
import com.example.app.support.PostgresTestcontainer;
import com.example.app.users.entity.UserEntity;
import com.example.app.users.exception.DuplicateUsernameException;
import com.example.app.users.model.User;
import com.example.app.users.model.UserId;
import com.example.app.users.model.UserSummary;
import com.example.app.users.model.UserSummaryFilter;
import com.example.app.users.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.jdbc.Sql;

/** La implementación JPA de UserRepository contra PostgreSQL. Ver JpaOrderRepositoryTest. */
@DataJpaTest
@Sql(statements = {"delete from user_roles", "delete from users"})
@Import({JpaUserRepository.class, JpaAuditingConfig.class, PostgresTestcontainer.class})
@WithMockUser("test-repository") // la auditoría (created_by, updated_by) necesita a alguien
class JpaUserRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private UserRepository repository;

    @Autowired
    private SpringDataUserRepository jpa;

    @Autowired
    private EntityManager entityManager;

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private User save(String username, String email, Instant createdAt, Role... roles) {
        User user = User.create(username, "{noop}secreto", email, Set.of(roles), createdAt);
        repository.save(user);
        flushAndClear();
        return user;
    }

    @Test
    @DisplayName("Guarda un usuario con sus roles y lo encuentra por id y por username")
    void savesAndFinds() {
        User ana = save("ana", "ana@example.com", T0, Role.CUSTOMER, Role.CONSULTANT);

        User byId = repository.findById(ana.id()).orElseThrow();
        assertThat(byId.username()).isEqualTo("ana");
        assertThat(byId.email()).isEqualTo("ana@example.com");
        assertThat(byId.roles()).containsExactlyInAnyOrder(Role.CUSTOMER, Role.CONSULTANT);
        assertThat(byId.isEnabled()).isTrue();
        assertThat(byId.createdAt()).isEqualTo(T0);
        assertThat(byId.version()).isZero();
        assertThat(repository.findByUsername("ana")).contains(byId);
        assertThat(repository.findByUsername("nadie")).isEmpty();
        assertThat(repository.findById(new UserId(UUID.randomUUID()))).isEmpty();
    }

    @Test
    @DisplayName("Cambiar roles y estado reemplaza las filas de user_roles; created_by se conserva y updated_by cambia")
    void updatesRolesAndAudit() {
        User ana = save("ana", null, T0, Role.CUSTOMER);
        AuthenticatedUser admin = new AuthenticatedUser(UUID.randomUUID(), "admin", Set.of(Role.ADMIN));

        User read = repository.findById(ana.id()).orElseThrow();
        read.replaceRoles(Set.of(Role.CONSULTANT, Role.ADMIN), new UserId(admin.id()));
        read.disable(new UserId(admin.id()));
        RunAs.user(admin, () -> repository.save(read));
        flushAndClear();

        User updated = repository.findById(ana.id()).orElseThrow();
        assertThat(updated.roles()).containsExactlyInAnyOrder(Role.CONSULTANT, Role.ADMIN);
        assertThat(updated.isEnabled()).isFalse();
        UserEntity row = jpa.findById(ana.id().value()).orElseThrow();
        assertThat(row.getCreatedBy()).isEqualTo("test-repository");
        assertThat(row.getUpdatedBy()).isEqualTo(admin.id().toString());
        assertThat(row.getUpdatedAt()).isNotNull();
    }

    @Test
    @DisplayName("Dos usuarios con el mismo username → DuplicateUsernameException, no la de Spring")
    void duplicateSubject() {
        save("ana", null, T0, Role.CUSTOMER);

        User twin = User.create("ana", "{noop}secreto", null, Set.of(), T0);
        assertThatThrownBy(() -> repository.save(twin))
                .isInstanceOf(DuplicateUsernameException.class)
                .hasMessageContaining("ana");
    }

    @Test
    @DisplayName("Guardar con una versión vieja → ConcurrentUpdateException")
    void staleVersion() {
        User ana = save("ana", null, T0, Role.CUSTOMER);
        UserId actor = UserId.newId();

        User first = repository.findById(ana.id()).orElseThrow();
        flushAndClear();
        User second = repository.findById(ana.id()).orElseThrow();

        first.disable(actor);
        repository.save(first);
        flushAndClear();

        second.replaceRoles(Set.of(Role.ADMIN), actor);
        assertThatThrownBy(() -> repository.save(second)).isInstanceOf(ConcurrentUpdateException.class);
    }

    // ───────────────────────────── camino de solo lectura ─────────────────────────────

    @Test
    @DisplayName("findSummaries: el más nuevo primero, con sus roles, paginado")
    void summariesNewestFirst() {
        User oldest = save("ana", "a@example.com", T0, Role.CUSTOMER);
        User middle = save("bea", "b@example.com", T0.plusSeconds(60));
        User newest = save("carla", "c@example.com", T0.plusSeconds(120), Role.ADMIN, Role.CONSULTANT);

        PageResult<UserSummary> first = repository.findSummaries(UserSummaryFilter.none(), PageQuery.of(0, 2));
        PageResult<UserSummary> second = repository.findSummaries(UserSummaryFilter.none(), PageQuery.of(1, 2));

        assertThat(first.content()).extracting(UserSummary::id).containsExactly(newest.id(), middle.id());
        assertThat(first.content().get(0).roles()).containsExactlyInAnyOrder(Role.ADMIN, Role.CONSULTANT);
        assertThat(first.content().get(1).roles()).as("sin roles").isEmpty();
        assertThat(second.content()).extracting(UserSummary::id).containsExactly(oldest.id());
        assertThat(first.totalElements()).isEqualTo(3);
    }

    @Test
    @DisplayName("findSummaries: filtra por rol (aunque el usuario tenga varios) y ordena por email")
    void summariesFilteredAndSorted() {
        User consultant = save("zoe", "z@example.com", T0, Role.CONSULTANT, Role.CUSTOMER);
        User both = save("yago", "a@example.com", T0.plusSeconds(1), Role.CONSULTANT);
        save("xavi", "m@example.com", T0.plusSeconds(2), Role.CUSTOMER);

        PageResult<UserSummary> consultants = repository.findSummaries(
                new UserSummaryFilter(Role.CONSULTANT), PageQuery.of(0, 10, SortOrder.asc("email")));

        assertThat(consultants.content()).extracting(UserSummary::id).containsExactly(both.id(), consultant.id());
        assertThat(consultants.content().get(1).roles())
                .as("trae todos sus roles, no solo el filtrado")
                .containsExactlyInAnyOrder(Role.CONSULTANT, Role.CUSTOMER);
    }

    @Test
    @DisplayName("findSummaries: ordenar por un campo que no está en la lista → InvalidRequestException")
    void unknownSortField() {
        assertThatThrownBy(() -> repository.findSummaries(
                        UserSummaryFilter.none(), PageQuery.of(0, 10, SortOrder.asc("enabled"))))
                .isInstanceOf(InvalidRequestException.class)
                .satisfies(
                        ex -> assertThat(((InvalidRequestException) ex).properties())
                                .containsEntry(
                                        "errors",
                                        Map.of(
                                                "sort",
                                                "no se puede ordenar por 'enabled'; valores permitidos: createdAt, email, username")));
    }

    @Test
    @DisplayName("findSummaries: una página vacía no consulta roles")
    void emptyPage() {
        assertThat(repository
                        .findSummaries(UserSummaryFilter.none(), PageQuery.of(0, 10))
                        .content())
                .isEqualTo(List.of());
    }
}
