package com.example.app.users;

import static com.example.app.support.TestJwt.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.support.IntegrationTest;
import com.example.app.support.TestJwt;
import com.example.app.support.TestLogs;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Administrar usuarios de punta a punta: solo ADMIN, sin dejar a la aplicación sin administradores,
 * y cada cambio queda en el registro de eventos de seguridad (security.audit).
 */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class UserIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("ADMIN cambia los roles de un usuario: se ve en el listado y queda en el registro")
    void replaceRoles(CapturedOutput output) throws Exception {
        String username = TestJwt.newUsername("ascendido");
        String id = idOf(username);
        assertThat(TestLogs.messages(output))
                .contains("event=USER_CREATED actor=system user=" + id + " username=\"" + username
                        + "\" roles=[CUSTOMER]");

        replaceRoles(id, "[\"consultant\", \"CUSTOMER\"]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", contains("CONSULTANT", "CUSTOMER")));

        mockMvc.perform(get("/api/users/{id}", id).with(as(TestJwt.ADMIN)))
                .andExpect(jsonPath("$.roles", contains("CONSULTANT", "CUSTOMER")));
        mockMvc.perform(get("/api/users").with(as(TestJwt.ADMIN)).param("role", "CONSULTANT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItem(id)));
        assertThat(TestLogs.messages(output))
                .contains("event=ROLES_CHANGED actor=" + idOf(TestJwt.ADMIN) + " user=" + id
                        + " from=[CUSTOMER] to=[CONSULTANT, CUSTOMER]");
    }

    @Test
    @DisplayName("Deshabilitado → su token responde 401 desde la siguiente petición; habilitado → vuelve a entrar")
    void disableAndEnable(CapturedOutput output) throws Exception {
        String username = TestJwt.newUsername("bloqueado");
        String id = idOf(username);

        mockMvc.perform(post("/api/users/{id}/disable", id).with(as(TestJwt.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(get("/api/users/me").with(as(username)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("El usuario está deshabilitado"));

        mockMvc.perform(post("/api/users/{id}/enable", id).with(as(TestJwt.ADMIN)))
                .andExpect(jsonPath("$.enabled").value(true));
        mockMvc.perform(get("/api/users/me").with(as(username))).andExpect(status().isOk());

        assertThat(TestLogs.messages(output))
                .contains("event=USER_DISABLED actor=" + idOf(TestJwt.ADMIN) + " user=" + id)
                .contains(
                        "event=AUTHENTICATION_FAILED request=\"GET /api/users/me\" reason=\"El usuario está deshabilitado\"")
                .contains("event=USER_ENABLED actor=" + idOf(TestJwt.ADMIN) + " user=" + id);
    }

    @Test
    @DisplayName(
            "Un ADMIN no puede quitarse ADMIN ni deshabilitarse (422): la aplicación nunca se queda sin administradores")
    void adminCannotLockThemselvesOut() throws Exception {
        String admin = idOf(TestJwt.ADMIN);

        replaceRoles(admin, "[\"CUSTOMER\"]")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("No puedes quitarte a ti mismo el rol ADMIN"));
        mockMvc.perform(post("/api/users/{id}/disable", admin).with(as(TestJwt.ADMIN)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("No puedes deshabilitarte a ti mismo"));

        mockMvc.perform(get("/api/users/me").with(as(TestJwt.ADMIN)))
                .andExpect(jsonPath("$.roles", hasItem("ADMIN")))
                .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    @DisplayName("Un CUSTOMER no administra usuarios: ni listar, ni darse roles, ni deshabilitar → 403")
    void onlyAdminManagesUsers() throws Exception {
        String username = TestJwt.newUsername("curioso");
        String id = idOf(username);

        mockMvc.perform(get("/api/users").with(as(username))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/{id}", id).with(as(username))).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/users/{id}/roles", id)
                        .with(as(username))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"roles\": [\"ADMIN\"] }"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/users/{id}/disable", idOf(TestJwt.ADMIN)).with(as(username)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/me").with(as(username))).andExpect(jsonPath("$.roles", contains("CUSTOMER")));
    }

    @Test
    @DisplayName("Rol que no existe → 400; usuario que no existe → 404; orden no permitido → 400")
    void invalidRequests() throws Exception {
        replaceRoles(idOf(TestJwt.newUsername("x")), "[\"ROOT\"]")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.roles").value("valores permitidos: ADMIN, CUSTOMER, CONSULTANT"));
        mockMvc.perform(get("/api/users").with(as(TestJwt.ADMIN)).param("role", "ROOT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.role").exists());
        mockMvc.perform(get("/api/users").with(as(TestJwt.ADMIN)).param("sort", "enabled"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/users/{id}", UUID.randomUUID()).with(as(TestJwt.ADMIN)))
                .andExpect(status().isNotFound());
    }

    private ResultActions replaceRoles(String id, String rolesJson) throws Exception {
        return mockMvc.perform(put("/api/users/{id}/roles", id)
                .with(as(TestJwt.ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"roles\": " + rolesJson + " }"));
    }

    private String idOf(String username) throws Exception {
        String body = mockMvc.perform(get("/api/users/me").with(as(username)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }
}
