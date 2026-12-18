package com.example.app.orders;

import static com.example.app.support.TestJwt.as;
import static com.example.app.support.TestJwt.bearer;
import static com.example.app.support.TestProducts.line;
import static com.example.app.support.TestProducts.order;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.support.IntegrationTest;
import com.example.app.support.TestJwt;
import com.example.app.support.TestLogs;
import com.example.app.support.TestProducts;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Quién puede hacer qué con las órdenes, de punta a punta: tokens firmados de verdad, validados con
 * las reglas de producción, y los roles leídos de PostgreSQL.
 *
 *                 crear   ver / listar        cancelar   confirmar
 *   ADMIN           ✔     todas               todas          ✔
 *   CONSULTANT      ✘     todas                 ✘            ✘
 *   CUSTOMER        ✔     las suyas           las suyas      ✘
 *   sin roles       ✘       ✘                   ✘            ✘
 */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class OrderSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestProducts products;

    /** El JSON de una orden válida: una línea de un producto del catálogo. */
    private String orderJson;

    @BeforeEach
    void createProduct() {
        orderJson = order(line(products.create("Teclado", "10.00"), 1));
    }

    @Autowired
    private JdbcTemplate jdbc;

    // ───────────────────────────── 401: el token ─────────────────────────────

    @Test
    @DisplayName("Token caducado, de otro emisor, con otra firma, sin sub, de un usuario que no existe o roto → 401")
    void invalidTokens(CapturedOutput output) throws Exception {
        String username = TestJwt.newUsername("token");
        Map<String, String> tokens = Map.of(
                "caducado", TestJwt.expiredToken(username),
                "otro emisor", TestJwt.tokenFromAnotherIssuer(username),
                "otra firma", TestJwt.tokenSignedWithAnotherKey(username),
                "sin sub", TestJwt.sign(TestJwt.claims(" ").build()),
                "usuario que no existe", TestJwt.token(TestJwt.newUsername("fantasma")),
                "roto", "esto-no-es-un-jwt");

        for (Map.Entry<String, String> token : tokens.entrySet()) {
            mockMvc.perform(get("/api/orders").with(bearer(token.getValue())))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("invalid_token")))
                    .andExpect(jsonPath("$.title").value("No autenticado"))
                    .andExpect(jsonPath("$.detail").value("Falta el token de acceso o no es válido"));
        }
        assertThat(TestLogs.messages(output)).contains("event=AUTHENTICATION_FAILED request=\"GET /api/orders\"");
        assertThat(output).as("nunca se escribe el token").doesNotContain(tokens.get("caducado"));
    }

    @Test
    @DisplayName("Con un token válido, cada usuario ve su perfil en /api/users/me (sin contraseña ni hash)")
    void meShowsTheUser() throws Exception {
        String username = TestJwt.newUsername("nuevo");

        mockMvc.perform(get("/api/users/me").with(as(username)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.roles", contains("CUSTOMER")))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    // ───────────────────────────── CUSTOMER ─────────────────────────────

    @Test
    @DisplayName("CUSTOMER: ve, lista y cancela solo lo suyo; lo ajeno es 404 y confirmar es 403")
    void customerOnlyHandlesOwnOrders(CapturedOutput output) throws Exception {
        String ana = TestJwt.newUsername("ana");
        String luis = TestJwt.newUsername("luis");
        String anaOrder = create(ana);
        String luisOrder = create(luis);

        mockMvc.perform(get("/api/orders/{id}", anaOrder).with(as(ana))).andExpect(status().isOk());
        mockMvc.perform(get("/api/orders/{id}", luisOrder).with(as(ana)))
                .andExpect(status().isNotFound()) // ni siquiera sabe que existe
                .andExpect(jsonPath("$.title").value("Orden no encontrada"));

        mockMvc.perform(get("/api/orders").with(as(ana)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[*].id", contains(anaOrder)));
        mockMvc.perform(get("/api/orders").with(as(ana)).param("customerId", idOf(luis)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Solo puedes consultar tus propias órdenes"));

        mockMvc.perform(post("/api/orders/{id}/cancel", luisOrder).with(as(ana)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/orders/{id}", luisOrder).with(as(luis)))
                .andExpect(jsonPath("$.status").value("PENDING"));

        mockMvc.perform(post("/api/orders/{id}/confirm", anaOrder).with(as(ana)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Acceso denegado"))
                .andExpect(jsonPath("$.detail").value("No tienes permiso para esta operación"));
        assertThat(TestLogs.messages(output)).contains("event=ACCESS_DENIED actor=" + idOf(ana));

        mockMvc.perform(post("/api/orders/{id}/cancel", anaOrder).with(as(ana)))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    // ───────────────────────────── CONSULTANT ─────────────────────────────

    @Test
    @DisplayName("CONSULTANT: ve y lista las órdenes de todos, pero no crea, ni confirma, ni cancela")
    void consultantOnlyReads() throws Exception {
        String consultant = TestJwt.newUsername("consultor");
        replaceRoles(consultant, "CONSULTANT");
        String customer = TestJwt.newUsername("cliente");
        String order = create(customer);

        mockMvc.perform(get("/api/orders/{id}", order).with(as(consultant))).andExpect(status().isOk());
        mockMvc.perform(get("/api/orders").with(as(consultant)).param("customerId", idOf(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(order)));

        mockMvc.perform(post("/api/orders")
                        .with(as(consultant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/orders/{id}/confirm", order).with(as(consultant)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/orders/{id}/cancel", order).with(as(consultant)))
                .andExpect(status().isForbidden());
    }

    // ───────────────────────────── ADMIN y sin roles ─────────────────────────────

    @Test
    @DisplayName("ADMIN confirma la orden de un cliente; created_by y updated_by dicen quién hizo cada cosa")
    void adminConfirmsAndAuditRecordsWho() throws Exception {
        String customer = TestJwt.newUsername("auditado");
        String order = create(customer);

        mockMvc.perform(post("/api/orders/{id}/confirm", order).with(as(TestJwt.ADMIN)))
                .andExpect(status().isOk());

        Map<String, Object> audit = jdbc.queryForMap(
                "select created_by, updated_by, updated_at from orders where id = ?", UUID.fromString(order));
        assertThat(audit).containsEntry("created_by", idOf(customer)).containsEntry("updated_by", idOf(TestJwt.ADMIN));
        assertThat(audit.get("updated_at")).isNotNull();
    }

    @Test
    @DisplayName("Un usuario sin roles se autentica (ve su perfil) pero no puede tocar las órdenes → 403")
    void userWithoutRoles() throws Exception {
        String nobody = TestJwt.newUsername("sin-roles");
        replaceRoles(nobody);

        mockMvc.perform(get("/api/users/me").with(as(nobody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").isEmpty());
        mockMvc.perform(get("/api/orders").with(as(nobody))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/orders")
                        .with(as(nobody))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson))
                .andExpect(status().isForbidden());
    }

    // ───────────────────────────── ayudas ─────────────────────────────

    private String create(String username) throws Exception {
        String body = mockMvc.perform(post("/api/orders")
                        .with(as(username))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    /** El id del usuario de ese sub (lo da de alta si es nuevo). */
    private String idOf(String username) throws Exception {
        String body = mockMvc.perform(get("/api/users/me").with(as(username)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private void replaceRoles(String username, String... roles) throws Exception {
        String json = roles.length == 0 ? "[]" : "[\"" + String.join("\",\"", roles) + "\"]";
        mockMvc.perform(put("/api/users/{id}/roles", idOf(username))
                        .with(as(TestJwt.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"roles\": " + json + " }"))
                .andExpect(status().isOk());
    }
}
