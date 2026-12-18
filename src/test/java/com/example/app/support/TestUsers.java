package com.example.app.support;

import com.example.app.shared.model.Role;
import com.example.app.shared.security.AuthenticatedUser;
import com.example.app.shared.security.RunAs;
import com.example.app.shared.security.UserAccountProvider;
import com.example.app.users.dto.CreateUserRequest;
import com.example.app.users.service.UserService;
import java.util.List;
import org.springframework.boot.test.context.TestComponent;

/**
 * Da de alta los usuarios de los tests de integración, por el mismo UserService que usa
 * POST /api/users. IntegrationTest lo incluye y TestJwt.as lo usa solo.
 *
 * Todos tienen la contraseña PASSWORD, para los tests del login.
 */
@TestComponent
public class TestUsers {

    public static final String PASSWORD = "contraseña-de-prueba";

    private final UserService userService;
    private final UserAccountProvider accounts;

    public TestUsers(UserService userService, UserAccountProvider accounts) {
        this.userService = userService;
        this.accounts = accounts;
    }

    /** Si el usuario no existe, lo da de alta: ADMIN si es TestJwt.ADMIN, si no CUSTOMER. */
    public void ensure(String username) {
        RunAs.system(() -> {
            if (accounts.findByUsername(username).isEmpty()) {
                create(username, null, TestJwt.ADMIN.equals(username) ? Role.ADMIN : Role.CUSTOMER);
            }
        });
    }

    /** Da de alta un usuario nuevo y lo devuelve listo para RunAs.user. */
    public AuthenticatedUser create(String username, String email, Role... roles) {
        List<String> names = List.of(roles).stream().map(Role::name).toList();
        return RunAs.system(() -> {
            userService.createUser(new CreateUserRequest(username, PASSWORD, email, names));
            return accounts.findByUsername(username).orElseThrow().toAuthenticatedUser();
        });
    }
}
