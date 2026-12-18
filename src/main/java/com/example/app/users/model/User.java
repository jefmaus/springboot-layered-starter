package com.example.app.users.model;

import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.model.Role;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Capa: model (Java puro). Un usuario de la aplicación: con qué nombre inicia sesión, el hash de su
 * contraseña, sus roles y si puede entrar.
 *
 * El model guarda el hash de la contraseña, nunca la contraseña: la calcula el service con
 * el PasswordEncoder de Spring Security (BCrypt). Por eso no aparece en toString()
 * ni en ninguna respuesta del API.
 *
 * Las reglas que protegen a la aplicación de quedarse sin administradores:
 *   - Nadie puede quitarse a sí mismo el rol ADMIN.
 *   - Nadie puede deshabilitarse a sí mismo.
 *
 * Como solo un ADMIN cambia roles o deshabilita usuarios, y nunca a sí mismo, siempre queda al
 * menos un ADMIN activo: el que hizo el cambio.
 */
public class User {

    /** Letras, números y . _ - @ |, sin espacios: así el nombre viaja sin problemas en el token. */
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._@|-]{3,100}");

    private final UserId id;
    private final String username;
    private final String passwordHash;
    private final String email;
    private final Instant createdAt;
    private final Long version;
    private boolean enabled;
    private Set<Role> roles;

    private User(
            UserId id,
            String username,
            String passwordHash,
            String email,
            boolean enabled,
            Set<Role> roles,
            Instant createdAt,
            Long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.username = Objects.requireNonNull(username, "username");
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash");
        this.email = email;
        this.enabled = enabled;
        this.roles = copy(roles);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.version = version;
    }

    /**
     * Da de alta a un usuario. Nace habilitado.
     *
     * passwordHash: el hash de su contraseña (nunca la contraseña)
     * roles: los roles iniciales; puede estar vacío (no podrá hacer nada hasta que un ADMIN le dé uno)
     * Lanza BusinessException si el nombre de usuario no es válido o falta el hash
     */
    public static User create(String username, String passwordHash, String email, Set<Role> roles, Instant createdAt) {
        if (username == null || !USERNAME.matcher(username).matches()) {
            throw new BusinessException(
                    "El nombre de usuario debe tener de 3 a 100 letras, números o . _ - @ |, sin espacios");
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new BusinessException("El usuario debe tener una contraseña");
        }
        return new User(UserId.newId(), username, passwordHash, blankToNull(email), true, roles, createdAt, null);
    }

    /** Reconstruye un usuario guardado. No repite las reglas de creación. */
    public static User restore(
            UserId id,
            String username,
            String passwordHash,
            String email,
            boolean enabled,
            Set<Role> roles,
            Instant createdAt,
            Long version) {
        return new User(id, username, passwordHash, email, enabled, roles, createdAt, version);
    }

    // ───────────────────────────── reglas de negocio ─────────────────────────────

    /**
     * Reemplaza todos los roles del usuario.
     *
     * actor: quién hace el cambio
     * Lanza BusinessException si el actor intenta quitarse su propio rol ADMIN
     */
    public void replaceRoles(Set<Role> newRoles, UserId actor) {
        Objects.requireNonNull(newRoles, "newRoles");
        if (id.equals(actor) && roles.contains(Role.ADMIN) && !newRoles.contains(Role.ADMIN)) {
            throw new BusinessException("No puedes quitarte a ti mismo el rol ADMIN");
        }
        roles = copy(newRoles);
    }

    /**
     * Le quita el acceso: no puede iniciar sesión, y desde la siguiente petición su token responde 401.
     *
     * Lanza BusinessException si el actor intenta deshabilitarse a sí mismo
     */
    public void disable(UserId actor) {
        if (id.equals(actor)) {
            throw new BusinessException("No puedes deshabilitarte a ti mismo");
        }
        enabled = false;
    }

    public void enable() {
        enabled = true;
    }

    // ───────────────────────────── lectura (sin setters) ─────────────────────────────

    public UserId id() {
        return id;
    }

    /** Con lo que inicia sesión. Único y no cambia; también es el sub de sus tokens. */
    public String username() {
        return username;
    }

    /** El hash de la contraseña (BCrypt), nunca la contraseña. */
    public String passwordHash() {
        return passwordHash;
    }

    /** Opcional (null): solo sirve para enviarle avisos. */
    public String email() {
        return email;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** Conjunto inmutable; puede estar vacío. */
    public Set<Role> roles() {
        return roles;
    }

    public Instant createdAt() {
        return createdAt;
    }

    /** La versión leída de la base de datos; null en un usuario nuevo. Ver Order.version. */
    public Long version() {
        return version;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof User other && id.equals(other.id));
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    /** Sin el email ni el hash de la contraseña: los usuarios aparecen en logs. */
    @Override
    public String toString() {
        return "User[id=%s, username=%s, enabled=%s, roles=%s]".formatted(id, username, enabled, roles);
    }

    private static Set<Role> copy(Set<Role> roles) {
        return roles.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(roles));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
