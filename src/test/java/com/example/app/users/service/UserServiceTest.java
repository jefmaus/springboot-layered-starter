package com.example.app.users.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.exception.InvalidRequestException;
import com.example.app.shared.model.Role;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.security.AuthenticatedUser;
import com.example.app.shared.security.CurrentUser;
import com.example.app.users.dto.CreateUserRequest;
import com.example.app.users.dto.ReplaceRolesRequest;
import com.example.app.users.dto.UserResponse;
import com.example.app.users.exception.UserNotFoundException;
import com.example.app.users.model.User;
import com.example.app.users.model.UserSummary;
import com.example.app.users.model.UserSummaryFilter;
import com.example.app.users.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * El service de usuarios con un repository simulado. Quién puede llamar a cada método
 * (@PreAuthorize) lo prueba UserIntegrationTest; aquí, qué hace cada uno.
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    @Mock
    private UserRepository userRepository;

    @Mock
    private CurrentUser currentUser;

    private final PasswordEncoder passwordEncoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();

    private UserService service;

    private final User admin = User.create("admin", "{noop}secreto", null, Set.of(Role.ADMIN), T0);
    private final User ana = User.create("ana", "{noop}secreto", "ana@example.com", Set.of(Role.CUSTOMER), T0);

    @BeforeEach
    void setUp() {
        service = new UserService(userRepository, currentUser, passwordEncoder);
    }

    @Test
    @DisplayName("createUser: guarda el hash BCrypt de la contraseña (nunca la contraseña) y sus roles")
    void createUser() {
        UserResponse created = service.createUser(
                new CreateUserRequest("luis", "una-contraseña-larga", "luis@example.com", List.of("customer")));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        User user = saved.getValue();
        assertThat(user.username()).isEqualTo("luis");
        assertThat(user.passwordHash()).startsWith("{bcrypt}").doesNotContain("una-contraseña-larga");
        assertThat(passwordEncoder.matches("una-contraseña-larga", user.passwordHash()))
                .isTrue();
        assertThat(user.roles()).containsExactly(Role.CUSTOMER);
        assertThat(created.username()).isEqualTo("luis");
        assertThat(created.roles()).containsExactly("CUSTOMER");
    }

    @Test
    @DisplayName("createUser: un rol que no existe es un 400 y no guarda nada")
    void createUserWithUnknownRole() {
        assertThatThrownBy(() -> service.createUser(
                        new CreateUserRequest("luis", "una-contraseña-larga", null, List.of("ROOT"))))
                .isInstanceOf(InvalidRequestException.class);
        verifyNoInteractions(userRepository);
    }

    private void actingAs(User user) {
        given(currentUser.get()).willReturn(new AuthenticatedUser(user.id().value(), user.username(), user.roles()));
    }

    private void stored(User user) {
        given(userRepository.findById(user.id())).willReturn(Optional.of(user));
    }

    @Test
    @DisplayName("getMe: devuelve el usuario de la petición")
    void getMe() {
        actingAs(ana);
        stored(ana);

        UserResponse me = service.getMe();

        assertThat(me.id()).isEqualTo(ana.id().toString());
        assertThat(me.email()).isEqualTo("ana@example.com");
        assertThat(me.roles()).containsExactly("CUSTOMER");
        assertThat(me.enabled()).isTrue();
    }

    @Test
    @DisplayName("getUser: un id que no existe → UserNotFoundException con el id")
    void getUnknownUser() {
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> service.getUser(unknown))
                .isInstanceOf(UserNotFoundException.class)
                .satisfies(ex ->
                        assertThat(((UserNotFoundException) ex).properties()).containsEntry("userId", unknown));
    }

    @Test
    @DisplayName("findUsers: convierte el rol en filtro y la página en DTOs")
    void findUsers() {
        PageQuery page = PageQuery.of(0, 10);
        UserSummary summary = new UserSummary(ana.id(), ana.username(), ana.email(), true, Set.of(Role.CUSTOMER), T0);
        given(userRepository.findSummaries(new UserSummaryFilter(Role.CUSTOMER), page))
                .willReturn(PageResult.of(List.of(summary), page, 1));
        given(userRepository.findSummaries(UserSummaryFilter.none(), page))
                .willReturn(PageResult.of(List.of(), page, 0));

        PageResult<UserResponse> result = service.findUsers("customer", page);

        assertThat(result.content())
                .singleElement()
                .satisfies(user -> assertThat(user.roles()).containsExactly("CUSTOMER"));
        assertThat(service.findUsers(null, page).content()).isEmpty(); // sin rol: sin filtro
    }

    @Test
    @DisplayName("findUsers: un rol que no existe → InvalidRequestException (400), sin consultar")
    void findUsersWithUnknownRole() {
        assertThatThrownBy(() -> service.findUsers("SUPERADMIN", PageQuery.of(0, 10)))
                .isInstanceOf(InvalidRequestException.class)
                .satisfies(ex -> assertThat(((InvalidRequestException) ex).properties())
                        .containsEntry("errors", Map.of("role", "valores permitidos: ADMIN, CUSTOMER, CONSULTANT")));
        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("replaceRoles: reemplaza los roles y guarda")
    void replaceRoles() {
        actingAs(admin);
        stored(ana);

        UserResponse response =
                service.replaceRoles(ana.id().value(), new ReplaceRolesRequest(List.of("CONSULTANT", "customer")));

        assertThat(response.roles()).containsExactly("CONSULTANT", "CUSTOMER");
        verify(userRepository).save(ana);
    }

    @Test
    @DisplayName("replaceRoles: un rol inválido → 400 antes de leer nada")
    void replaceRolesWithUnknownRole() {
        assertThatThrownBy(() -> service.replaceRoles(ana.id().value(), new ReplaceRolesRequest(List.of("ROOT"))))
                .isInstanceOf(InvalidRequestException.class);
        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("replaceRoles: el ADMIN que intenta quitarse ADMIN → BusinessException y nada se guarda")
    void cannotRemoveOwnAdmin() {
        actingAs(admin);
        stored(admin);

        assertThatThrownBy(() -> service.replaceRoles(admin.id().value(), new ReplaceRolesRequest(List.of())))
                .isInstanceOf(BusinessException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("disable / enable: cambian el estado y guardan")
    void disableAndEnable() {
        actingAs(admin);
        stored(ana);

        assertThat(service.disable(ana.id().value()).enabled()).isFalse();
        assertThat(service.enable(ana.id().value()).enabled()).isTrue();
        verify(userRepository, org.mockito.Mockito.times(2)).save(ana);
    }

    @Test
    @DisplayName("disable: el ADMIN que intenta deshabilitarse → BusinessException y nada se guarda")
    void cannotDisableSelf() {
        actingAs(admin);
        stored(admin);

        assertThatThrownBy(() -> service.disable(admin.id().value())).isInstanceOf(BusinessException.class);
        verify(userRepository, never()).save(any());
    }
}
