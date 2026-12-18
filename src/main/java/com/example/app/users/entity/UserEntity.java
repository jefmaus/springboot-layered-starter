package com.example.app.users.entity;

import com.example.app.shared.entity.AuditedEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Capa: entity. Las tablas users y user_roles.
 *
 * La clave es un UUID propio, no el nombre de usuario: las tablas que apuntan a un usuario no
 * dependen de su nombre, que es solo una columna con restricción única. password_hash guarda el
 * hash BCrypt (nunca la contraseña).
 *
 * Los roles se guardan por nombre en user_roles, una fila por rol; la clave
 * (user_id, role) impide repetir un rol.
 */
@Entity
@Table(name = "users")
public class UserEntity extends AuditedEntity {

    @Id
    private UUID id;

    @Column(nullable = false, length = 100)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(length = 320)
    private String email;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Bloqueo optimista, como en OrderEntity. */
    @Version
    private Long version;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role", nullable = false, length = 20)
    private Set<String> roles = new HashSet<>();

    protected UserEntity() {}

    public UserEntity(
            UUID id,
            String username,
            String passwordHash,
            String email,
            boolean enabled,
            Set<String> roles,
            Instant createdAt,
            Long version) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.email = email;
        this.enabled = enabled;
        this.roles = new HashSet<>(roles);
        this.createdAt = createdAt;
        this.version = version;
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getEmail() {
        return email;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Set<String> getRoles() {
        return roles;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Long getVersion() {
        return version;
    }
}
