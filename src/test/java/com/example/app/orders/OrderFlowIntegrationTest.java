package com.example.app.orders;

import static com.example.app.support.TestJwt.as;
import static com.example.app.support.TestProducts.line;
import static com.example.app.support.TestProducts.order;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.support.IntegrationTest;
import com.example.app.support.TestJwt;
import com.example.app.support.TestProducts;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * De punta a punta, con todas las capas de verdad, ida y vuelta:
 *   HTTP + token → seguridad → OrderController → OrderService → Order (model)
 *     → OrderRepository → PostgreSQL
 *
 * Los permisos en detalle (quién puede y quién no) los prueba OrderSecurityIntegrationTest;
 * aquí, el camino normal de cada operación.
 */
@IntegrationTest
class OrderFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestProducts products;

    @Test
    @DisplayName("Crear → consultar → confirmar (ADMIN) → confirmar otra vez (409) → cancelar → listar")
    void lifecycle() throws Exception {
        String customer = TestJwt.newUsername("cliente");
        UUID keyboard = products.create("Teclado", "10.00");
        UUID monitor = products.create("Monitor", "150.50");
        String body = mockMvc.perform(post("/api/orders")
                        .with(as(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(order(line(keyboard, 2), line(monitor, 1))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = JsonPath.read(body, "$.id");
        String customerId = JsonPath.read(body, "$.customerId");

        mockMvc.perform(get("/api/users/me").with(as(customer)))
                .andExpect(jsonPath("$.id").value(customerId)); // la orden es del usuario del token

        mockMvc.perform(get("/api/orders/{id}", id).with(as(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.total").value(170.5));

        mockMvc.perform(post("/api/orders/{id}/confirm", id).with(as(TestJwt.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mockMvc.perform(post("/api/orders/{id}/confirm", id).with(as(TestJwt.ADMIN)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.currentStatus").value("CONFIRMED"));

        mockMvc.perform(post("/api/orders/{id}/cancel", id).with(as(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/orders").with(as(customer)).param("status", "CANCELLED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItem(id)));
    }

    @Test
    @DisplayName("Listado paginado de punta a punta: 3 órdenes de un cliente, de 2 en 2, la más nueva primero")
    void pagedListing() throws Exception {
        String customer = TestJwt.newUsername("paginas");
        String first = create(customer, "10.00");
        String second = create(customer, "30.00");
        String third = create(customer, "20.00");

        // Un CUSTOMER ve solo sus órdenes: no hace falta filtrar por cliente.
        mockMvc.perform(get("/api/orders").with(as(customer)).param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[*].id", contains(third, second)))
                .andExpect(jsonPath("$.content[0].itemCount").value(1))
                .andExpect(jsonPath("$.content[0].total").value(20.0))
                .andExpect(jsonPath("$.content[0].items").doesNotExist());

        mockMvc.perform(get("/api/orders").with(as(customer)).param("size", "2").param("page", "1"))
                .andExpect(jsonPath("$.content[*].id", contains(first)));

        mockMvc.perform(get("/api/orders").with(as(customer)).param("sort", "total,desc"))
                .andExpect(jsonPath("$.content[*].id", contains(second, third, first)));

        mockMvc.perform(get("/api/orders").with(as(customer)).param("sort", "version"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.sort").value(startsWith("no se puede ordenar por 'version'")));
    }

    private String create(String customer, String unitPrice) throws Exception {
        UUID product = products.create("Teclado", unitPrice);
        String body = mockMvc.perform(post("/api/orders")
                        .with(as(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(order(line(product, 1))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Test
    @DisplayName("El nombre y el precio salen del catálogo y se copian: cambiar el producto no cambia la orden")
    void pricesComeFromTheCatalog() throws Exception {
        String customer = TestJwt.newUsername("precios");
        UUID mouse = products.create("Ratón", "25.00");
        String body = mockMvc.perform(post("/api/orders")
                        .with(as(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        // Un cliente que intenta poner su precio: el campo no existe y se ignora
                        .content("{ \"items\": [ { \"productId\": \"%s\", \"quantity\": 2, \"unitPrice\": 0.01 } ] }"
                                .formatted(mouse)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].productId").value(mouse.toString()))
                .andExpect(jsonPath("$.items[0].productName").value("Ratón"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(25.0))
                .andExpect(jsonPath("$.total").value(50.0))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = JsonPath.read(body, "$.id");

        mockMvc.perform(put("/api/products/{id}", mouse)
                        .with(as(TestJwt.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"name\": \"Ratón Pro\", \"price\": 99.00, \"active\": true }"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/{id}", id).with(as(customer)))
                .andExpect(jsonPath("$.items[0].productName").value("Ratón"))
                .andExpect(jsonPath("$.total").value(50.0));
    }

    @Test
    @DisplayName("Un producto que no existe o que está retirado no se puede pedir → 422; sin productId → 400")
    void unavailableProducts() throws Exception {
        String customer = TestJwt.newUsername("retirado");
        UUID retired = products.create("Cable VGA", "4.99");
        mockMvc.perform(put("/api/products/{id}", retired)
                        .with(as(TestJwt.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"name\": \"Cable VGA\", \"price\": 4.99, \"active\": false }"))
                .andExpect(status().isOk());

        for (UUID product : List.of(retired, UUID.randomUUID())) {
            mockMvc.perform(post("/api/orders")
                            .with(as(customer))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(order(line(product, 1))))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.title").value("Producto no disponible"))
                    .andExpect(jsonPath("$.productId").value(product.toString()));
        }

        mockMvc.perform(post("/api/orders")
                        .with(as(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"items\": [ { \"quantity\": 1 } ] }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['items[0].productId']").value("es obligatorio"));
    }

    @Test
    @DisplayName("Una orden que no existe → 404")
    void unknown() throws Exception {
        mockMvc.perform(get("/api/orders/{id}", "00000000-0000-0000-0000-000000000000")
                        .with(as(TestJwt.ADMIN)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Una orden sin líneas pasa el DTO pero la rechaza el model → 422")
    void emptyOrder() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .with(as(TestJwt.newUsername("vacia")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"items\": [] }"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La orden debe tener al menos una línea"));
    }
}
