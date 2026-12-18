package com.example.app.users.demo;

import com.example.app.shared.model.Role;
import com.example.app.shared.security.RunAs;
import com.example.app.shared.security.UserAccountProvider;
import com.example.app.users.dto.CreateUserRequest;
import com.example.app.users.service.UserService;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * ════════════════════════════════════════════════════════════════════════════════════════════
 *  SOLO PARA PROBAR EL BACKEND. ELIMINAR ANTES DE IR A PRODUCCIÓN.
 * ════════════════════════════════════════════════════════════════════════════════════════════
 *
 * Capa: demo. Al arrancar, crea un usuario de prueba por cada rol, con la contraseña igual
 * al nombre de usuario, para poder iniciar sesión y probar el API (Postman, requests.http,
 * Swagger) desde el primer momento:
 *
 *   usuario      contraseña   rol
 *   admin        admin        ADMIN       puede ejecutar todas las operaciones
 *   customer     customer     CUSTOMER    crea sus órdenes y solo ve y cancela las suyas
 *   consultant   consultant   CONSULTANT  ve y lista todas las órdenes, sin modificar ninguna
 *
 *   POST /api/auth/login   {"username": "admin", "password": "admin"}   → {"accessToken": "eyJ..."}
 *
 * Solo corre la primera vez: si un usuario ya existe, no lo toca (ni su contraseña ni sus
 * roles). Los roles (ADMIN, CUSTOMER, CONSULTANT) no los crea esta clase: están en la tabla
 * roles desde la migración V2__users_create_tables.sql, porque la
 * aplicación los necesita siempre, también cuando esta clase ya no exista.
 *
 * Por qué hay que eliminarla: son contraseñas conocidas por cualquiera que lea este
 * código, y más cortas de lo que el API permite (8 caracteres como mínimo: se saltan esa regla
 * porque no pasan por el controller). Con ellas, cualquiera entra como ADMIN.
 *
 * Cómo eliminarla (las tres cosas):
 *   1. Borrar esta clase (users/demo/TestUsersLoader.java) y su test
 *      (users/demo/TestUsersLoaderTest.java).
 *   2. Borrar el bloque app.users.test-users de application.yml y de
 *      application-dev.yml (marcados con "ELIMINAR junto con TestUsersLoader"), y su
 *      entrada en META-INF/additional-spring-configuration-metadata.json.
 *   3. Si ya corrió en una base de datos que se va a conservar, borrar esos tres usuarios, o al
 *      menos deshabilitarlos (POST /api/users/{id}/disable) después de crear un ADMIN de
 *      verdad con POST /api/users.
 *
 * Mientras exista, solo corre con app.users.test-users.enabled=true. En
 * application.yml (producción) está en false, y SecureDefaultsIntegrationTest
 * hace fallar el build si alguien lo enciende ahí; en application-dev.yml está en
 * true. Escribe un aviso en el log cada vez que arranca, para que no pase desapercibida.
 *
 * Corre antes que los demás datos de ejemplo (por el @Order(0)): OrderDemoDataLoader crea las
 * órdenes de customer. Crea los usuarios con el mismo UserService que usa el API, ejecutando como
 * system (RunAs.system), así que pasan por las mismas reglas del model y quedan en la auditoría.
 */
@Component
@Order(0)
@ConditionalOnBooleanProperty("app.users.test-users.enabled")
public class TestUsersLoader implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(TestUsersLoader.class);

    /** Nombre de usuario = contraseña. */
    private static final List<TestUser> USERS = List.of(
            new TestUser("admin", Role.ADMIN),
            new TestUser("customer", Role.CUSTOMER),
            new TestUser("consultant", Role.CONSULTANT));

    private final UserService userService;
    private final UserAccountProvider accounts;

    public TestUsersLoader(UserService userService, UserAccountProvider accounts) {
        this.userService = userService;
        this.accounts = accounts;
    }

    @Override
    public void run(String... args) {
        log.warn("[PRUEBAS] Usuarios de prueba activos (admin/admin, customer/customer, consultant/consultant):"
                + " elimina TestUsersLoader antes de ir a producción");
        RunAs.system(() -> USERS.forEach(this::createIfMissing));
    }

    private void createIfMissing(TestUser user) {
        if (accounts.findByUsername(user.username()).isPresent()) {
            log.info("[PRUEBAS] El usuario {} ya existe: no se toca", user.username());
            return;
        }
        userService.createUser(new CreateUserRequest(
                user.username(),
                user.username(),
                user.username() + "@example.com",
                List.of(user.role().name())));
        log.info("[PRUEBAS] Usuario de prueba {} creado con el rol {}", user.username(), user.role());
    }

    private record TestUser(String username, Role role) {}
}
