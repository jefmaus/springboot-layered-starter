package com.example.app;

import static com.example.app.support.TestJwt.bearer;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.orders.demo.OrderDemoDataLoader;
import com.example.app.support.IntegrationTest;
import com.example.app.users.demo.TestUsersLoader;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * El perfil dev enciende las comodidades de desarrollo. La base de datos de compose.yaml no se usa
 * aquí: los tests ponen su contenedor.
 */
@IntegrationTest
@ActiveProfiles("dev")
class DevProfileIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrderDemoDataLoader orderDemoData;

    @Autowired
    private TestUsersLoader testUsers;

    @Test
    @DisplayName("dev: OpenAPI sin token, con page, size y sort en el listado y el esquema bearer para Authorize")
    void openApiDocumentsPaginationAndSecurity() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("springboot-layered-starter API"))
                .andExpect(jsonPath(
                        "$.paths['/api/orders'].get.parameters[*].name",
                        containsInAnyOrder("page", "size", "sort", "status", "customerId")))
                .andExpect(jsonPath("$.paths['/api/orders'].get.parameters[*].name", not(hasItem("pageQuery"))))
                .andExpect(jsonPath("$.components.securitySchemes.bearer-jwt.scheme")
                        .value("bearer"))
                .andExpect(jsonPath("$.security[0].bearer-jwt").exists());
    }

    @Test
    @DisplayName("dev: los usuarios de prueba inician sesión con su contraseña, customer ve sus órdenes y"
            + " volver a arrancar no duplica nada")
    void testUsersAndDemoDataLoadedOnce() throws Exception {
        testUsers.run(); // como un segundo spring-boot:run contra la misma base
        orderDemoData.run();

        mockMvc.perform(get("/api/orders").with(bearer(login("customer"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].status", containsInAnyOrder("CONFIRMED", "PENDING")));
        mockMvc.perform(get("/api/users/me").with(bearer(login("consultant"))))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("CONSULTANT")));
        mockMvc.perform(get("/api/users/me").with(bearer(login("admin"))))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("ADMIN")));
    }

    /** Inicia sesión con la contraseña de prueba (igual al nombre) y devuelve el token. */
    private String login(String username) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, username)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    @Test
    @DisplayName("dev: CORS deja llamar al API desde el servidor de desarrollo de un frontend")
    void corsForLocalFrontends() throws Exception {
        mockMvc.perform(options("/api/orders")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }
}
