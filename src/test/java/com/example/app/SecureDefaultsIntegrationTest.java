package com.example.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.notifications.client.EmailClient;
import com.example.app.notifications.client.log.LoggingEmailClient;
import com.example.app.orders.demo.OrderDemoDataLoader;
import com.example.app.products.demo.ProductDemoDataLoader;
import com.example.app.support.IntegrationTest;
import com.example.app.support.TestJwt;
import com.example.app.users.demo.TestUsersLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

/**
 * Sin perfil (como arranca el jar en producción si nadie activa uno), no se expone nada pensado
 * para desarrollo y nada responde sin un token válido. Si alguien enciende algo de esto en
 * application.yml, o deja una ruta abierta, este test falla.
 */
@IntegrationTest
class SecureDefaultsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private Environment environment;

    @Test
    @DisplayName("Sin perfil: ni OpenAPI ni Swagger UI")
    void noDevelopmentEndpoints() throws Exception {
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Sin perfil: no se cargan datos de ejemplo ni los usuarios de prueba (admin/admin...)")
    void noDemoData() {
        assertThat(environment.getProperty("app.users.test-users.enabled"))
                .as("los usuarios de prueba tienen contraseñas conocidas: nunca en producción")
                .isEqualTo("false");
        assertThat(context.getBeansOfType(TestUsersLoader.class)).isEmpty();
        assertThat(context.getBeansOfType(OrderDemoDataLoader.class)).isEmpty();
        assertThat(context.getBeansOfType(ProductDemoDataLoader.class)).isEmpty();
    }

    @Test
    @DisplayName("Sin perfil: Actuator en otro puerto (el de gestión no se publica), y logs en JSON")
    void managementOnItsOwnPortAndJsonLogs() {
        String managementPort = environment.getProperty("management.server.port");
        assertThat(managementPort)
                .as("si Actuator compartiera puerto con el API, /actuator/prometheus quedaría público")
                .isNotBlank()
                .isNotEqualTo(environment.getProperty("server.port", "8080"));
        assertThat(environment.getProperty("management.endpoints.web.exposure.include"))
                .isEqualTo("health, info, prometheus");
        assertThat(environment.getProperty("management.endpoint.health.show-details"))
                .isEqualTo("never");
        assertThat(environment.getProperty("logging.structured.format.console")).isEqualTo("ecs");
        assertThat(environment.getProperty("logging.file.name"))
                .as("en un contenedor no se escriben archivos")
                .isNull();
    }

    @Test
    @DisplayName("Sin perfil: los emails solo se registran en el log; salir a un proveedor se enciende a propósito")
    void noOutgoingEmail() {
        assertThat(context.getBean(EmailClient.class)).isInstanceOf(LoggingEmailClient.class);
    }

    @Test
    @DisplayName("Sin token → 401 en ProblemDetail con WWW-Authenticate: Bearer, en todo el API")
    void everythingNeedsAToken() throws Exception {
        for (RequestBuilder request : new RequestBuilder[] {
            get("/api/orders"),
            post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{}"),
            get("/api/users/me"),
            get("/api/users"),
            get("/api/products"),
            get("/api/una-ruta-que-no-existe") // tampoco revela qué rutas existen: 401, no 404
        }) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")))
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.title").value("No autenticado"));
        }
    }

    @Test
    @DisplayName("Fuera del API solo responde lo que se abre a propósito: lo demás, 403 aunque haya token")
    void routesOutsideTheApiAreDenied() throws Exception {
        mockMvc.perform(get("/una-ruta-fuera-del-api").with(TestJwt.as(TestJwt.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Acceso denegado"));
        mockMvc.perform(get("/una-ruta-fuera-del-api")).andExpect(status().isUnauthorized());
        // Dentro del API, una ruta que no existe sigue siendo 404 para quien tiene token.
        mockMvc.perform(get("/api/una-ruta-que-no-existe").with(TestJwt.as(TestJwt.ADMIN)))
                .andExpect(status().isNotFound());
        // Los metadatos de OAuth2 que anuncia la cabecera WWW-Authenticate siguen públicos.
        mockMvc.perform(get("/.well-known/oauth-protected-resource")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Sin perfil: CORS cerrado, ninguna web ajena puede llamar al API desde el navegador")
    void corsClosedByDefault() throws Exception {
        mockMvc.perform(options("/api/orders")
                        .header(HttpHeaders.ORIGIN, "https://web-ajena.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}
