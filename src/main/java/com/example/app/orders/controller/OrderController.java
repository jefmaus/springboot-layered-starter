package com.example.app.orders.controller;

import com.example.app.orders.dto.CreateOrderRequest;
import com.example.app.orders.dto.OrderResponse;
import com.example.app.orders.dto.OrderSummaryResponse;
import com.example.app.orders.service.OrderService;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Capa: controller.
 *
 * Traduce HTTP a una llamada al service y la respuesta a JSON. Nada más: no tiene reglas, no
 * abre transacciones y no conoce el repository, la entity ni el model.
 *
 *   POST /api/orders                → OrderService.createOrder
 *   GET  /api/orders                → OrderService.findOrders   (paginado: page, size, sort, status, customerId)
 *   GET  /api/orders/{id}           → OrderService.getOrder
 *   POST /api/orders/{id}/confirm   → OrderService.confirmOrder
 *   POST /api/orders/{id}/cancel    → OrderService.cancelOrder
 *
 * Los errores no se capturan aquí: las excepciones suben y shared.web.GlobalExceptionHandler
 * elige el código HTTP.
 *
 * Quién puede llamar a cada ruta lo dice su @PreAuthorize (ADR 0016). De quién es cada orden
 * lo comprueba OrderService, que es quien la tiene cargada.
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER')")
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        OrderResponse created = orderService.createOrder(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    /**
     * Listado paginado de resúmenes (sin líneas).
     *
     * ?page=0&size=20&sort=createdAt,desc&status=PENDING&customerId=<uuid>. La página llega ya
     * validada como PageQuery (ver shared.web.PageQueryArgumentResolver).
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'CONSULTANT', 'CUSTOMER')")
    public PageResult<OrderSummaryResponse> findOrders(
            PageQuery page,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID customerId) {
        return orderService.findOrders(status, customerId, page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'CONSULTANT', 'CUSTOMER')")
    public OrderResponse getOrder(@PathVariable UUID id) {
        return orderService.getOrder(id);
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasRole('ADMIN')")
    public OrderResponse confirmOrder(@PathVariable UUID id) {
        return orderService.confirmOrder(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER')")
    public OrderResponse cancelOrder(@PathVariable UUID id) {
        return orderService.cancelOrder(id);
    }
}
