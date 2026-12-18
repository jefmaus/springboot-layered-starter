package com.example.app.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.app.shared.model.Role;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/** Del token validado al usuario de la aplicación: los roles salen de nuestra base, no del token. */
class JwtUserAuthenticationConverterTest {

    private static final UUID ID = UUID.randomUUID();

    private final UserAccountProvider accounts = mock(UserAccountProvider.class);
    private final JwtUserAuthenticationConverter converter = new JwtUserAuthenticationConverter(accounts);

    private static Jwt token() {
        return Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject("ana")
                .claim("roles", List.of("ADMIN")) // los roles del token NO dan permisos: mandan los de la base
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
    }

    @Test
    @DisplayName("Busca al usuario por el sub (su nombre); sus roles de la base son sus authorities")
    void convertsToUserAuthentication() {
        given(accounts.findByUsername("ana"))
                .willReturn(Optional.of(new UserAccount(ID, "ana", Set.of(Role.CUSTOMER), true)));

        var authentication = converter.convert(token());

        assertThat(authentication.getPrincipal()).isEqualTo(new AuthenticatedUser(ID, "ana", Set.of(Role.CUSTOMER)));
        assertThat(AuthorityUtils.authorityListToSet(authentication.getAuthorities()))
                .containsExactly("ROLE_CUSTOMER");
    }

    @Test
    @DisplayName("La búsqueda corre como system: el usuario todavía no está autenticado")
    void looksUpAsSystem() {
        given(accounts.findByUsername("ana")).willAnswer(invocation -> {
            assertThat(new CurrentUser().get()).isEqualTo(AuthenticatedUser.SYSTEM);
            return Optional.of(new UserAccount(ID, "ana", Set.of(), true));
        });

        assertThat(converter.convert(token()).getAuthorities()).isEmpty();
    }

    @Test
    @DisplayName("Usuario deshabilitado → DisabledException (401), aunque el token sea válido")
    void disabledUser() {
        given(accounts.findByUsername("ana"))
                .willReturn(Optional.of(new UserAccount(ID, "ana", Set.of(Role.ADMIN), false)));

        assertThatThrownBy(() -> converter.convert(token()))
                .isInstanceOf(DisabledException.class)
                .hasMessage("El usuario está deshabilitado");
    }

    @Test
    @DisplayName("Usuario que ya no existe → 401, aunque el token sea válido")
    void unknownUser() {
        given(accounts.findByUsername("ana")).willReturn(Optional.empty());

        assertThatThrownBy(() -> converter.convert(token())).isInstanceOf(InvalidBearerTokenException.class);
    }
}
