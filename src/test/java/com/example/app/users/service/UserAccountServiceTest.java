package com.example.app.users.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.example.app.shared.model.Role;
import com.example.app.shared.security.UserAccount;
import com.example.app.users.model.User;
import com.example.app.users.model.UserId;
import com.example.app.users.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

/** Los usuarios tal como los pide la seguridad: en el login (con el hash) y en cada petición (con los roles). */
@ExtendWith(MockitoExtension.class)
class UserAccountServiceTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserAccountService service;

    private static User user(String username, String passwordHash, boolean enabled, Role... roles) {
        return User.restore(UserId.newId(), username, passwordHash, null, enabled, Set.of(roles), T0, 0L);
    }

    @Test
    @DisplayName("findByUsername: el id, el nombre, los roles y si está habilitado; si no existe, vacío")
    void findByUsername() {
        User ana = user("ana", "{noop}secreto", false, Role.CUSTOMER, Role.CONSULTANT);
        given(userRepository.findByUsername("ana")).willReturn(Optional.of(ana));
        given(userRepository.findByUsername("nadie")).willReturn(Optional.empty());

        assertThat(service.findByUsername("ana"))
                .contains(new UserAccount(ana.id().value(), "ana", Set.of(Role.CUSTOMER, Role.CONSULTANT), false));
        assertThat(service.findByUsername("nadie")).isEmpty();
    }

    @Test
    @DisplayName("loadUserByUsername: el hash para comparar la contraseña, si está habilitado y sus roles")
    void loadUserByUsername() {
        given(userRepository.findByUsername("ana"))
                .willReturn(Optional.of(user("ana", "{bcrypt}hash", false, Role.CUSTOMER)));

        UserDetails details = service.loadUserByUsername("ana");

        assertThat(details.getUsername()).isEqualTo("ana");
        assertThat(details.getPassword()).isEqualTo("{bcrypt}hash");
        assertThat(details.isEnabled()).isFalse();
        assertThat(details.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_CUSTOMER");
    }

    @Test
    @DisplayName("loadUserByUsername: si no existe → UsernameNotFoundException (el login responde el mismo 401)")
    void unknownUser() {
        given(userRepository.findByUsername("nadie")).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserByUsername("nadie")).isInstanceOf(UsernameNotFoundException.class);
    }
}
