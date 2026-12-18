package com.example.app.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.shared.model.Role;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Las piezas que leen o fijan el usuario de la petición: RunAs, CurrentUser,
 * UserAuthentication y el auditor de JPA.
 */
class SecurityContextTest {

    private static final AuthenticatedUser ANA =
            new AuthenticatedUser(UUID.randomUUID(), "ana", Set.of(Role.CUSTOMER, Role.CONSULTANT));

    private final CurrentUser currentUser = new CurrentUser();
    private final SecurityAuditorAware auditor = new SecurityAuditorAware();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("RunAs: dentro, el usuario indicado; al salir, el contexto anterior (aunque haya excepción)")
    void runAsRestoresPreviousContext() {
        assertThat(RunAs.user(ANA, currentUser::get)).isEqualTo(ANA);
        assertThat(RunAs.system(() -> RunAs.user(ANA, currentUser::get)))
                .as("anidado")
                .isEqualTo(ANA);
        assertThat(RunAs.system(currentUser::get)).isEqualTo(AuthenticatedUser.SYSTEM);

        assertThatThrownBy(() -> RunAs.system(() -> {
                    throw new IllegalStateException("falla");
                }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("CurrentUser sin nadie autenticado → AuthenticationCredentialsNotFoundException (401), nunca null")
    void currentUserRequiresAuthentication() {
        assertThatThrownBy(currentUser::get).isInstanceOf(AuthenticationCredentialsNotFoundException.class);

        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken("otro", null, List.of()));
        assertThatThrownBy(currentUser::get).isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }

    @Test
    @DisplayName("UserAuthentication: authorities ROLE_<rol>, nombre = id, sin credenciales")
    void userAuthentication() {
        UserAuthentication authentication = new UserAuthentication(ANA);

        assertThat(AuthorityUtils.authorityListToSet(authentication.getAuthorities()))
                .containsExactlyInAnyOrder("ROLE_CUSTOMER", "ROLE_CONSULTANT");
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getName()).isEqualTo(ANA.id().toString());
        assertThat(authentication.getCredentials()).isNull();
        assertThat(authentication)
                .isEqualTo(new UserAuthentication(ANA))
                .hasSameHashCodeAs(new UserAuthentication(ANA));
        assertThat(authentication).isNotEqualTo(new UserAuthentication(AuthenticatedUser.SYSTEM));
    }

    @Test
    @DisplayName("Auditor: id del usuario, 'system', o vacío (nunca null) si no hay nadie o es anónimo")
    void auditor() {
        assertThat(auditor.getCurrentAuditor()).isEmpty();

        SecurityContextHolder.getContext()
                .setAuthentication(new AnonymousAuthenticationToken(
                        "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertThat(auditor.getCurrentAuditor()).isEmpty();

        assertThat(RunAs.user(ANA, auditor::getCurrentAuditor))
                .contains(ANA.id().toString());
        assertThat(RunAs.system(auditor::getCurrentAuditor)).contains("system");
    }

    @Test
    @DisplayName("AuthenticatedUser: copia los roles, consulta por rol y reconoce a SYSTEM")
    void authenticatedUser() {
        assertThat(ANA.hasRole(Role.CUSTOMER)).isTrue();
        assertThat(ANA.hasRole(Role.ADMIN)).isFalse();
        assertThat(ANA.hasAnyRole(Role.ADMIN, Role.CONSULTANT)).isTrue();
        assertThat(ANA.hasAnyRole(Role.ADMIN)).isFalse();
        assertThat(ANA.isSystem()).isFalse();
        assertThat(AuthenticatedUser.SYSTEM.isSystem()).isTrue();
        assertThat(AuthenticatedUser.SYSTEM.auditName()).isEqualTo("system");
        assertThat(new AuthenticatedUser(UUID.randomUUID(), "sin-roles", Set.of()).roles())
                .isEmpty();
        assertThatThrownBy(() -> ANA.roles().add(Role.ADMIN)).isInstanceOf(UnsupportedOperationException.class);
    }
}
