package com.example.app.users.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.model.Role;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Las reglas del usuario, sin Spring ni base de datos. */
class UserTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    private static User admin() {
        return User.create("admin", "{noop}secreto", "admin@example.com", Set.of(Role.ADMIN), T0);
    }

    @Test
    @DisplayName("create: nace habilitado, con sus roles y el email sin espacios")
    void create() {
        User user = User.create("ana", "{noop}secreto", "  ana@example.com ", Set.of(Role.CUSTOMER), T0);

        assertThat(user.isEnabled()).isTrue();
        assertThat(user.username()).isEqualTo("ana");
        assertThat(user.email()).isEqualTo("ana@example.com");
        assertThat(user.roles()).containsExactly(Role.CUSTOMER);
        assertThat(user.createdAt()).isEqualTo(T0);
        assertThat(user.version()).isNull();
    }

    @Test
    @DisplayName("create: sin roles y sin email también vale")
    void createWithoutRolesOrEmail() {
        User user = User.create("nuevo", "{noop}secreto", " ", Set.of(), T0);

        assertThat(user.roles()).isEmpty();
        assertThat(user.email()).isNull();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                " ",
                "ab",
                "con espacio",
                "ñandú",
                "demasiado-largo-0123456789-0123456789-0123456789-0123456789-0123456789-0123456789-0123456789-0123456789"
            })
    @DisplayName("create: el nombre de usuario tiene de 3 a 100 letras, números o . _ - @ |, sin espacios")
    void rejectsInvalidUsername(String username) {
        assertThatThrownBy(() -> User.create(username, "{noop}secreto", null, Set.of(), T0))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("nombre de usuario");
    }

    @Test
    @DisplayName("create: sin hash de contraseña no hay usuario")
    void passwordIsRequired() {
        assertThatThrownBy(() -> User.create("ana", " ", null, Set.of(), T0))
                .isInstanceOf(BusinessException.class)
                .hasMessage("El usuario debe tener una contraseña");
    }

    @Test
    @DisplayName("Los roles que devuelve no se pueden modificar desde fuera")
    void rolesAreImmutable() {
        User user = User.create("ana", "{noop}secreto", null, Set.of(Role.CUSTOMER), T0);

        assertThatThrownBy(() -> user.roles().add(Role.ADMIN)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("replaceRoles: un ADMIN cambia los roles de otro, incluido quitarle ADMIN")
    void adminReplacesOthersRoles() {
        User other = User.create("otro", "{noop}secreto", null, Set.of(Role.ADMIN, Role.CUSTOMER), T0);

        other.replaceRoles(Set.of(Role.CONSULTANT), admin().id());

        assertThat(other.roles()).containsExactly(Role.CONSULTANT);
    }

    @Test
    @DisplayName("replaceRoles: nadie se quita a sí mismo el rol ADMIN, y sus roles no cambian")
    void cannotRemoveOwnAdmin() {
        User admin = admin();

        assertThatThrownBy(() -> admin.replaceRoles(Set.of(Role.CUSTOMER), admin.id()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("No puedes quitarte a ti mismo el rol ADMIN");
        assertThat(admin.roles()).containsExactly(Role.ADMIN);
    }

    @Test
    @DisplayName("replaceRoles: un ADMIN sí puede añadirse otros roles si conserva ADMIN")
    void adminAddsRolesToSelf() {
        User admin = admin();

        admin.replaceRoles(Set.of(Role.ADMIN, Role.CONSULTANT), admin.id());

        assertThat(admin.roles()).containsExactlyInAnyOrder(Role.ADMIN, Role.CONSULTANT);
    }

    @Test
    @DisplayName("disable / enable: deshabilita a otro y lo vuelve a habilitar; a sí mismo, no")
    void disableAndEnable() {
        User admin = admin();
        User other = User.create("otro", "{noop}secreto", null, Set.of(Role.CUSTOMER), T0);

        other.disable(admin.id());
        assertThat(other.isEnabled()).isFalse();
        other.enable();
        assertThat(other.isEnabled()).isTrue();

        assertThatThrownBy(() -> admin.disable(admin.id()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("No puedes deshabilitarte a ti mismo");
        assertThat(admin.isEnabled()).isTrue();
    }

    @Test
    @DisplayName("Dos usuarios son el mismo si tienen el mismo id; toString no muestra el email ni el hash")
    void identityAndToString() {
        User user = User.create("ana", "{noop}secreto", "ana@example.com", Set.of(Role.CUSTOMER), T0);
        User restored = User.restore(user.id(), "ana", "{noop}secreto", null, false, Set.of(), T0, 3L);

        assertThat(restored).isEqualTo(user).hasSameHashCodeAs(user);
        assertThat(restored.version()).isEqualTo(3L);
        assertThat(user.toString()).contains("ana").doesNotContain("ana@example.com", "secreto");
    }
}
