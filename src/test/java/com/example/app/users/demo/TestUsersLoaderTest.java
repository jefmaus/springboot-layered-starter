package com.example.app.users.demo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.app.shared.model.Role;
import com.example.app.shared.security.UserAccount;
import com.example.app.shared.security.UserAccountProvider;
import com.example.app.users.dto.CreateUserRequest;
import com.example.app.users.service.UserService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * SOLO PARA PROBAR EL BACKEND: se borra junto con TestUsersLoader. Que el login de verdad
 * funcione con estos usuarios lo prueba DevProfileIntegrationTest.
 */
@ExtendWith(MockitoExtension.class)
class TestUsersLoaderTest {

    @Mock
    private UserService userService;

    @Mock
    private UserAccountProvider accounts;

    @InjectMocks
    private TestUsersLoader loader;

    @Test
    @DisplayName("Crea admin, customer y consultant (contraseña = nombre) con su rol")
    void createsTheThreeUsers() {
        given(accounts.findByUsername(any())).willReturn(Optional.empty());

        loader.run();

        verify(userService).createUser(new CreateUserRequest("admin", "admin", "admin@example.com", List.of("ADMIN")));
        verify(userService)
                .createUser(new CreateUserRequest("customer", "customer", "customer@example.com", List.of("CUSTOMER")));
        verify(userService)
                .createUser(new CreateUserRequest(
                        "consultant", "consultant", "consultant@example.com", List.of("CONSULTANT")));
    }

    @Test
    @DisplayName("Idempotente: si el usuario ya existe, no lo toca (ni su contraseña ni sus roles)")
    void skipsExistingUsers() {
        given(accounts.findByUsername(any()))
                .willReturn(Optional.of(new UserAccount(UUID.randomUUID(), "x", Set.of(Role.CUSTOMER), true)));

        loader.run();

        verify(userService, never()).createUser(any());
    }
}
