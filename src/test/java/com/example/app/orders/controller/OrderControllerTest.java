package com.example.app.orders.controller;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.orders.dto.OrderItemResponse;
import com.example.app.orders.dto.OrderResponse;
import com.example.app.orders.dto.OrderSummaryResponse;
import com.example.app.orders.exception.InvalidOrderStateException;
import com.example.app.orders.exception.OrderNotFoundException;
import com.example.app.orders.service.OrderService;
import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.exception.ConcurrentUpdateException;
import com.example.app.shared.exception.ForbiddenException;
import com.example.app.shared.exception.InvalidRequestException;
import com.example.app.shared.model.Role;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.pagination.SortOrder;
import com.example.app.support.ControllerTest;
import com.example.app.support.TestJwt;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Test de la capa controller: solo se levanta Spring MVC y el service es un mock.
 * Comprueba la traducción HTTP ⇄ service y que cada excepción acabe en su código HTTP.
 *
 * Con la seguridad de verdad: sin token, 401, y los @PreAuthorize de cada ruta. Las peticiones
 * llevan un ADMIN (TestJwt.withRoles), que puede llamar a todas, y roleNotAllowed prueba un rol
 * que no. Lo que depende de la orden (de quién es) está en el service, que es un mock: se prueba
 * en OrderSecurityIntegrationTest.
 */
@ControllerTest(OrderController.class)
class OrderControllerTest {

    private static final UUID ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID CUSTOMER = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final String VALID = """
            { "items": [ { "productId": "33333333-3333-3333-3333-333333333333", "quantity": 2 } ] }
            """;

    /** ADMIN puede llamar a todas las rutas: estos tests prueban la traducción HTTP, no los roles. */
    private static final RequestPostProcessor USER = TestJwt.withRoles(Role.ADMIN);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    private static OrderResponse response(String status) {
        return new OrderResponse(
                ID.toString(),
                "customer-1",
                status,
                List.of(new OrderItemResponse("SKU-1", "Teclado", 2, new BigDecimal("10.00"), new BigDecimal("20.00"))),
                new BigDecimal("20.00"),
                Instant.parse("2026-01-01T10:00:00Z"));
    }

    private static OrderSummaryResponse summary(String status) {
        return new OrderSummaryResponse(
                ID.toString(), "customer-1", status, new BigDecimal("20.00"), 1, Instant.parse("2026-01-01T10:00:00Z"));
    }

    @Test
    @DisplayName("POST /api/orders → 201, cabecera Location y el JSON del service")
    void create() throws Exception {
        given(orderService.createOrder(any())).willReturn(response("PENDING"));

        mockMvc.perform(post("/api/orders")
                        .with(USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/orders/" + ID)))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.items[0].subtotal").value(20.0))
                .andExpect(jsonPath("$.total").value(20.0));
    }

    @Test
    @DisplayName("Faltan campos → 400 con un error por campo, y el service ni se entera")
    void missingFields() throws Exception {
        String invalid = """
                { "items": [ { } ] }
                """;

        mockMvc.perform(post("/api/orders")
                        .with(USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Petición inválida"))
                .andExpect(jsonPath("$['errors']['items[0].productId']").value("es obligatorio"))
                .andExpect(jsonPath("$['errors']['items[0].quantity']").value("es obligatorio"));

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("JSON roto → 400 con un mensaje en español")
    void brokenJson() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .with(USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ esto no es json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El cuerpo no es un JSON válido"));

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("Un id que no es UUID → 400")
    void badId() throws Exception {
        mockMvc.perform(post("/api/orders/abc/confirm").with(USER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.id").value("no es un identificador válido"));

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("GET /api/orders sin parámetros → página 0 de 20, sin orden ni filtros, y el JSON de PageResult")
    void listWithDefaults() throws Exception {
        given(orderService.findOrders(any(), any(), any()))
                .willReturn(PageResult.of(List.of(summary("PENDING"), summary("CONFIRMED")), PageQuery.of(0, 20), 2));

        mockMvc.perform(get("/api/orders").with(USER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[1].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].itemCount").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(1));

        verify(orderService).findOrders(null, null, new PageQuery(0, 20, List.of()));
    }

    @Test
    @DisplayName("GET /api/orders con page, size, varios sort y filtros → llegan tal cual al service")
    void listWithParameters() throws Exception {
        given(orderService.findOrders(any(), any(), any())).willReturn(PageResult.of(List.of(), PageQuery.of(2, 5), 0));

        mockMvc.perform(get("/api/orders")
                        .with(USER)
                        .param("page", "2")
                        .param("size", "5")
                        .param("sort", "total,desc")
                        .param("sort", "customerId")
                        .param("status", "PENDING")
                        .param("customerId", CUSTOMER.toString()))
                .andExpect(status().isOk());

        verify(orderService)
                .findOrders(
                        "PENDING", CUSTOMER, PageQuery.of(2, 5, SortOrder.desc("total"), SortOrder.asc("customerId")));
    }

    @Test
    @DisplayName("Un customerId que no es UUID → 400, sin llamar al service")
    void badCustomerFilter() throws Exception {
        mockMvc.perform(get("/api/orders").param("customerId", "cliente-1").with(USER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.customerId").value("no es un identificador válido"));

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("Paginación inválida → 400 con cada error en su campo, sin llamar al service")
    void invalidPagination() throws Exception {
        mockMvc.perform(get("/api/orders")
                        .with(USER)
                        .param("page", "-1")
                        .param("size", "500")
                        .param("sort", "createdAt,sideways"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Petición inválida"))
                .andExpect(jsonPath("$.errors.page").value("debe ser mayor o igual que 0"))
                .andExpect(jsonPath("$.errors.size").value("debe estar entre 1 y 100"))
                .andExpect(jsonPath("$.errors.sort").value(startsWith("la dirección debe ser asc o desc")));

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("page o size que no son números → 400")
    void nonNumericPagination() throws Exception {
        mockMvc.perform(get("/api/orders").with(USER).param("page", "uno").param("size", "x"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.page").value("debe ser un número entero"))
                .andExpect(jsonPath("$.errors.size").value("debe ser un número entero"));

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("sort mal formado → 400")
    void malformedSort() throws Exception {
        mockMvc.perform(get("/api/orders").with(USER).param("sort", "a,b,c"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.sort").value(startsWith("formato esperado")));

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("InvalidRequestException desde el service (filtro u orden inválidos) → 400")
    void invalidFilterFromService() throws Exception {
        given(orderService.findOrders(any(), any(), any()))
                .willThrow(new InvalidRequestException("status", "valores permitidos: PENDING, CONFIRMED, CANCELLED"));

        mockMvc.perform(get("/api/orders").with(USER).param("status", "FOO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").value("valores permitidos: PENDING, CONFIRMED, CANCELLED"));
    }

    @Test
    @DisplayName("OrderNotFoundException → 404")
    void notFound() throws Exception {
        given(orderService.getOrder(ID)).willThrow(new OrderNotFoundException(ID));

        mockMvc.perform(get("/api/orders/{id}", ID).with(USER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Orden no encontrada"))
                .andExpect(jsonPath("$.orderId").value(ID.toString()));
    }

    @Test
    @DisplayName("InvalidOrderStateException → 409 con el estado actual y el pedido")
    void conflict() throws Exception {
        given(orderService.confirmOrder(ID)).willThrow(new InvalidOrderStateException(ID, "CANCELLED", "CONFIRMED"));

        mockMvc.perform(post("/api/orders/{id}/confirm", ID).with(USER))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.currentStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.targetStatus").value("CONFIRMED"));
    }

    @Test
    @DisplayName("Otra petición cambió la orden a la vez (@Version) → 409")
    void concurrentChange() throws Exception {
        given(orderService.cancelOrder(ID)).willThrow(new ConcurrentUpdateException("order", ID, null));

        mockMvc.perform(post("/api/orders/{id}/cancel", ID).with(USER))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("El recurso cambió mientras se procesaba"));
    }

    @Test
    @DisplayName("BusinessException → 422")
    void businessRule() throws Exception {
        given(orderService.createOrder(any()))
                .willThrow(new BusinessException("La orden debe tener al menos una línea"));

        mockMvc.perform(post("/api/orders")
                        .with(USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Regla de negocio violada"))
                .andExpect(jsonPath("$.detail").value("La orden debe tener al menos una línea"));
    }

    @Test
    @DisplayName("Error inesperado → 500 sin mostrar el mensaje interno")
    void unexpected() throws Exception {
        given(orderService.getOrder(ID)).willThrow(new IllegalStateException("contraseña de la BD en el mensaje"));

        mockMvc.perform(get("/api/orders/{id}", ID).with(USER))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Error interno"))
                .andExpect(jsonPath("$.detail").value("Ocurrió un error inesperado"));
    }

    // ───────────────────────────── seguridad ─────────────────────────────

    @Test
    @DisplayName("Sin token → 401 en ProblemDetail con WWW-Authenticate: Bearer, y el service ni se entera")
    void withoutToken() throws Exception {
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")))
                .andExpect(jsonPath("$.title").value("No autenticado"))
                .andExpect(jsonPath("$.detail").value("Falta el token de acceso o no es válido"));

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("Solo ADMIN confirma: CUSTOMER o CONSULTANT → 403 en ProblemDetail, y el service ni se entera")
    void roleNotAllowed() throws Exception {
        for (Role role : new Role[] {Role.CUSTOMER, Role.CONSULTANT}) {
            mockMvc.perform(post("/api/orders/{id}/confirm", ID).with(TestJwt.withRoles(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.title").value("Acceso denegado"))
                    .andExpect(jsonPath("$.detail").value("No tienes permiso para esta operación"));
        }

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("ForbiddenException (el recurso no es suyo) → 403 con el motivo")
    void resourceNotAllowed() throws Exception {
        given(orderService.findOrders(any(), any(), any()))
                .willThrow(new ForbiddenException("Solo puedes consultar tus propias órdenes"));

        mockMvc.perform(get("/api/orders").with(USER).param("customerId", CUSTOMER.toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Acceso denegado"))
                .andExpect(jsonPath("$.detail").value("Solo puedes consultar tus propias órdenes"));
    }
}
