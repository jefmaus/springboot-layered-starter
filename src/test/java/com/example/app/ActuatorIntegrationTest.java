package com.example.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.app.shared.web.RequestIdFilter;
import com.example.app.support.PostgresTestcontainer;
import com.example.app.support.TestJwt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * Actuator con servidores de verdad (puerto del API y puerto de gestión), tal como lo ven el
 * orquestador y Prometheus. MockMvc no sirve aquí: el puerto de gestión es otro servidor.
 */
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"app.orders.expiration.enabled=false", "app.events.resubmission.enabled=false"})
@Import({PostgresTestcontainer.class, TestJwt.class})
class ActuatorIntegrationTest {

    @LocalServerPort
    private int apiPort;

    @LocalManagementPort
    private int managementPort;

    private RestTestClient api;
    private RestTestClient management;

    @BeforeEach
    void clients() {
        api = RestTestClient.bindToServer()
                .baseUrl("http://localhost:" + apiPort)
                .build();
        management = RestTestClient.bindToServer()
                .baseUrl("http://localhost:" + managementPort)
                .build();
    }

    @Test
    @DisplayName("Sondas sin token: health, liveness y readiness (con la base) dan UP, sin detalles internos")
    void probes() {
        management
                .get()
                .uri("/actuator/health")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("UP")
                .jsonPath("$.components")
                .doesNotExist();
        management
                .get()
                .uri("/actuator/health/liveness")
                .exchange()
                .expectStatus()
                .isOk();
        management
                .get()
                .uri("/actuator/health/readiness")
                .exchange()
                .expectStatus()
                .isOk();
    }

    @Test
    @DisplayName("info trae la versión del build y la de Java")
    void info() {
        management
                .get()
                .uri("/actuator/info")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.build.artifact")
                .isEqualTo("springboot-layered-starter")
                .jsonPath("$.java.version")
                .exists();
    }

    @Test
    @DisplayName("prometheus: métricas HTTP, de la JVM y de los eventos, con la etiqueta application")
    void prometheus() {
        api.get().uri("/api/orders").exchange(); // al menos una petición HTTP medida

        String metrics = management
                .get()
                .uri("/actuator/prometheus")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult()
                .getResponseBody();

        assertThat(metrics)
                .contains("app_events_publications{application=\"springboot-layered-starter\",status=\"failed\"}")
                .contains("http_server_requests_seconds_count")
                .contains("jvm_memory_used_bytes")
                .contains("hikaricp_connections_active");
    }

    @Test
    @DisplayName("Lo que no está expuesto no existe, y en el puerto del API /actuator exige token")
    void nothingElseIsExposed() {
        // Un endpoint no expuesto no es "de Actuator": cae en la regla final, que lo niega (sin token, 401)
        management.get().uri("/actuator/env").exchange().expectStatus().isUnauthorized();
        management.get().uri("/actuator/heapdump").exchange().expectStatus().isUnauthorized();
        api.get().uri("/actuator/health").exchange().expectStatus().isUnauthorized();
        api.get().uri("/actuator/prometheus").exchange().expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("Toda respuesta del API lleva X-Request-Id, también un 401")
    void requestId() {
        api.get()
                .uri("/api/orders")
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectHeader()
                .exists(RequestIdFilter.HEADER);
        api.get()
                .uri("/api/orders")
                .header(RequestIdFilter.HEADER, "gateway-12345678")
                .exchange()
                .expectHeader()
                .valueEquals(RequestIdFilter.HEADER, "gateway-12345678");
    }
}
