package com.example.app.products.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.products.dto.CreateProductRequest;
import com.example.app.products.dto.ProductResponse;
import com.example.app.products.dto.UpdateProductRequest;
import com.example.app.products.exception.DuplicateSkuException;
import com.example.app.products.exception.ProductNotFoundException;
import com.example.app.products.service.ProductService;
import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.exception.ConcurrentUpdateException;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** HTTP ⇄ ProductService, con la seguridad HTTP de verdad y el service simulado. Ver OrderControllerTest. */
@ControllerTest(ProductController.class)
class ProductControllerTest {

    /** ADMIN puede llamar a todas las rutas: estos tests prueban la traducción HTTP, no los roles. */
    private static final RequestPostProcessor ADMIN = TestJwt.withRoles(Role.ADMIN);

    private static final UUID ID = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final ProductResponse KEYBOARD = new ProductResponse(
            ID.toString(), "SKU-1", "Teclado", new BigDecimal("10.00"), true, Instant.parse("2026-01-01T10:00:00Z"));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    @Test
    @DisplayName("POST /api/products → 201 con Location")
    void create() throws Exception {
        given(productService.createProduct(new CreateProductRequest("SKU-1", "Teclado", new BigDecimal("10.00"))))
                .willReturn(KEYBOARD);

        mockMvc.perform(post("/api/products")
                        .with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"sku\": \"SKU-1\", \"name\": \"Teclado\", \"price\": 10.00 }"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/products/" + ID))
                .andExpect(jsonPath("$.sku").value("SKU-1"));
    }

    @Test
    @DisplayName("POST con SKU inválido, sin nombre o sin precio → 400 por campo, sin llamar al service")
    void createInvalid() throws Exception {
        mockMvc.perform(post("/api/products")
                        .with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"sku\": \"SKU 1!\", \"name\": \" \" }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.sku").value("de 1 a 50 letras, números o guiones"))
                .andExpect(jsonPath("$.errors.name").value("es obligatorio"))
                .andExpect(jsonPath("$.errors.price").value("es obligatorio"));
        verifyNoInteractions(productService);
    }

    @Test
    @DisplayName("POST: SKU repetido → 409; precio no positivo → 422; sin permiso → 403; sin token → 401")
    void createErrors() throws Exception {
        String body = "{ \"sku\": \"SKU-1\", \"name\": \"Teclado\", \"price\": 10.00 }";
        given(productService.createProduct(any()))
                .willThrow(new DuplicateSkuException("SKU-1", null))
                .willThrow(new BusinessException("El precio del producto debe ser mayor que cero"));

        mockMvc.perform(post("/api/products")
                        .with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("SKU repetido"))
                .andExpect(jsonPath("$.sku").value("SKU-1"));
        mockMvc.perform(post("/api/products")
                        .with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnprocessableContent());
        mockMvc.perform(post("/api/products")
                        .with(TestJwt.withRoles(Role.CUSTOMER, Role.CONSULTANT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/products con active, page, size y sort → llegan tal cual al service")
    void list() throws Exception {
        given(productService.findProducts(any(), any())).willReturn(PageResult.of(List.of(), PageQuery.of(2, 5), 11));

        mockMvc.perform(get("/api/products")
                        .with(ADMIN)
                        .param("active", "true")
                        .param("page", "2")
                        .param("size", "5")
                        .param("sort", "price,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(11));

        verify(productService).findProducts("true", PageQuery.of(2, 5, SortOrder.desc("price")));
    }

    @Test
    @DisplayName("GET /api/products/{id} → 200; si no existe → 404")
    void getOne() throws Exception {
        given(productService.getProduct(ID)).willReturn(KEYBOARD);
        mockMvc.perform(get("/api/products/{id}", ID).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Teclado"));

        UUID unknown = UUID.randomUUID();
        given(productService.getProduct(unknown)).willThrow(new ProductNotFoundException(unknown));
        mockMvc.perform(get("/api/products/{id}", unknown).with(ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Producto no encontrado"));
    }

    @Test
    @DisplayName("PUT /api/products/{id} → 200; sin active → 400; edición simultánea → 409")
    void update() throws Exception {
        UpdateProductRequest request = new UpdateProductRequest("Teclado", new BigDecimal("12.00"), false);
        given(productService.updateProduct(ID, request))
                .willReturn(KEYBOARD)
                .willThrow(new ConcurrentUpdateException("product", ID, null));
        String body = "{ \"name\": \"Teclado\", \"price\": 12.00, \"active\": false }";

        mockMvc.perform(put("/api/products/{id}", ID)
                        .with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/products/{id}", ID)
                        .with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("El recurso cambió mientras se procesaba"));
        mockMvc.perform(put("/api/products/{id}", ID)
                        .with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"name\": \"Teclado\", \"price\": 12.00 }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.active").value("es obligatorio"));
    }
}
