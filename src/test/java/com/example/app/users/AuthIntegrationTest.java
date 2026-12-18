package com.example.app.users;

import static com.example.app.support.TestJwt.as;
import static com.example.app.support.TestJwt.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.both;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.shared.model.Role;
import com.example.app.support.IntegrationTest;
import com.example.app.support.TestJwt;
import com.example.app.support.TestLogs;
import com.example.app.support.TestUsers;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * El login de punta a punta: usuario y contraseña → token firmado → el token abre el API. Y lo que
 * no debe pasar: contraseñas en claro en la base, contraseñas o tokens en el log, o saber si un
 * usuario existe por la respuesta.
 */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestUsers users;

    @Autowired
    private JdbcTemplate jdbc;

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)));
    }

    @Test
    @DisplayName("Login correcto → token Bearer de 12 horas que abre el API; la base guarda solo el hash BCrypt")
    void loginReturnsAWorkingToken(CapturedOutput output) throws Exception {
        String ana = TestJwt.newUsername("login");
        users.create(ana, null, Role.CUSTOMER, Role.CONSULTANT);

        String body = login(ana, TestUsers.PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(
                        jsonPath("$.expiresIn").value(both(greaterThan(43_100)).and(lessThanOrEqualTo(43_200))))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String token = JsonPath.read(body, "$.accessToken");

        mockMvc.perform(get("/api/users/me").with(bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(ana))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("CUSTOMER", "CONSULTANT")));

        String hash = jdbc.queryForObject("select password_hash from users where username = ?", String.class, ana);
        assertThat(hash).startsWith("{bcrypt}$2").doesNotContain(TestUsers.PASSWORD);
        assertThat(TestLogs.messages(output)).contains("event=LOGIN user=");
        assertThat(output)
                .as("nunca se escriben ni la contraseña ni el token")
                .doesNotContain(TestUsers.PASSWORD)
                .doesNotContain(token);
    }

    @Test
    @DisplayName("Contraseña incorrecta o usuario que no existe → el mismo 401: no se sabe si el usuario existe")
    void wrongCredentials() throws Exception {
        String ana = TestJwt.newUsername("login");
        users.create(ana, null, Role.CUSTOMER);

        login(ana, "otra-contraseña")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Usuario o contraseña incorrectos"));
        login(TestJwt.newUsername("nadie"), TestUsers.PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Usuario o contraseña incorrectos"));
    }

    @Test
    @DisplayName("Usuario deshabilitado: con su contraseña → 401 deshabilitado; con otra, el 401 de siempre")
    void disabledUser() throws Exception {
        String luis = TestJwt.newUsername("login");
        String id = users.create(luis, null, Role.CUSTOMER).id().toString();
        mockMvc.perform(post("/api/users/{id}/disable", id).with(as(TestJwt.ADMIN)))
                .andExpect(status().isOk());

        login(luis, TestUsers.PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("El usuario está deshabilitado"));
        login(luis, "otra-contraseña")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Usuario o contraseña incorrectos"));
    }

    @Test
    @DisplayName("ADMIN crea un usuario por POST /api/users → 201, y ese usuario ya puede iniciar sesión como CUSTOMER")
    void adminCreatesUserWhoCanLogIn() throws Exception {
        String carla = TestJwt.newUsername("carla");

        mockMvc.perform(post("/api/users")
                        .with(as(TestJwt.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"clave-de-carla\",\"roles\":[\"CUSTOMER\"]}"
                                .formatted(carla)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(carla))
                .andExpect(jsonPath("$.password").doesNotExist());

        String token = JsonPath.read(
                login(carla, "clave-de-carla").andReturn().getResponse().getContentAsString(), "$.accessToken");
        mockMvc.perform(get("/api/users/me").with(bearer(token))).andExpect(jsonPath("$.roles", contains("CUSTOMER")));
    }

    @Test
    @DisplayName("POST /api/users: un CUSTOMER → 403; un nombre repetido → 409; datos inválidos → 400")
    void createUserErrors() throws Exception {
        String existing = TestJwt.newUsername("repetido");
        users.create(existing, null, Role.CUSTOMER);
        String json = "{\"username\":\"%s\",\"password\":\"una-clave-larga\",\"roles\":[]}";

        mockMvc.perform(post("/api/users")
                        .with(as(TestJwt.newUsername("cliente")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.formatted(TestJwt.newUsername("x"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/users")
                        .with(as(TestJwt.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.formatted(existing)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("El usuario ya existe"));
        mockMvc.perform(post("/api/users")
                        .with(as(TestJwt.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"con espacio\",\"password\":\"corta\",\"roles\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.password").value("de 8 a 72 caracteres"));
    }
}
