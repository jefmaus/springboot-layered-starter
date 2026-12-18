package com.example.app.users.repository.jpa;

import com.example.app.users.entity.UserEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Capa: repository (implementación JPA). La interfaz de Spring Data; solo la usa JpaUserRepository. */
public interface SpringDataUserRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByUsername(String username);

    /**
     * Camino de solo lectura: una página de usuarios sin sus roles. Los roles son una colección y no
     * caben en una proyección por fila; los trae findRoles para toda la página de una vez.
     */
    @Query(value = """
                    select new com.example.app.users.repository.jpa.UserSummaryRow(
                        u.id, u.username, u.email, u.enabled, u.createdAt)
                    from UserEntity u
                    where (:role is null or :role member of u.roles)
                    """, countQuery = """
                    select count(u) from UserEntity u
                    where (:role is null or :role member of u.roles)
                    """)
    Page<UserSummaryRow> findSummaries(String role, Pageable pageable);

    /** Los roles de los usuarios de una página: una consulta para toda la página, no una por usuario. */
    @Query("""
            select new com.example.app.users.repository.jpa.UserRoleRow(u.id, r)
            from UserEntity u join u.roles r
            where u.id in :userIds
            """)
    List<UserRoleRow> findRoles(Collection<UUID> userIds);
}
