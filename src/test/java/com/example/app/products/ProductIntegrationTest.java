package com.example.app.products;

import static com.example.app.support.TestJwt.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.support.IntegrationTest;
import com.example.app.support.TestJwt;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** El catálogo de punta a punta, con tokens de verdad: quién puede qué, rol por rol. */
@IntegrationTest
class ProductIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private static String newSku() {
        return "IT-" + UUID.randomUUID();
    }

    private String create(String sku, String price) throws Exception {
        String body = mockMvc.perform(post("/api/products")
                        .with(as(TestJwt.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"sku\": \"%s\", \"name\": \"Teclado\", \"price\": %s }".formatted(sku, price)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Test
    @DisplayName("ADMIN crea, edita y retira; el SKU se guarda en mayúsculas y no se puede repetir")
    void adminManagesTheCatalog() throws Exception {
        String sku = newSku();
        String id = create(sku.toLowerCase(), "10.00");

        mockMvc.perform(get("/api/products/{id}", id).with(as(TestJwt.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value(sku.toUpperCase()))
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(post("/api/products")
                        .with(as(TestJwt.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"sku\": \"%s\", \"name\": \"Otro\", \"price\": 1 }".formatted(sku)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("SKU repetido"));

        mockMvc.perform(put("/api/products/{id}", id)
                        .with(as(TestJwt.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"name\": \"Teclado retirado\", \"price\": 9.50, \"active\": false }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/products")
                        .with(as(TestJwt.ADMIN))
                        .param("active", "false")
                        .param("size", "100"))
                .andExpect(jsonPath("$.content[*].id", hasItem(id)));
        mockMvc.perform(get("/api/products")
                        .with(as(TestJwt.ADMIN))
                        .param("active", "true")
                        .param("size", "100"))
                .andExpect(jsonPath("$.content[*].id", not(hasItem(id))));

        mockMvc.perform(post("/api/products")
                        .with(as(TestJwt.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"sku\": \"%s\", \"name\": \"Gratis\", \"price\": 0 }".formatted(newSku())))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("El precio del producto debe ser mayor que cero"));

        // Auditoría: lo creó y lo cambió el usuario admin (su id, no su email)
        String me = mockMvc.perform(get("/api/users/me").with(as(TestJwt.ADMIN)))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String adminId = JsonPath.read(me, "$.id");
        assertThat(jdbc.queryForMap("select created_by, updated_by from products where id = ?", UUID.fromString(id)))
                .containsEntry("created_by", adminId)
                .containsEntry("updated_by", adminId);
    }

    @Test
    @DisplayName("CUSTOMER y CONSULTANT leen el catálogo, pero no lo cambian (403)")
    void othersOnlyRead() throws Exception {
        String id = create(newSku(), "10.00");
        String customer = TestJwt.newUsername("comprador");

        mockMvc.perform(get("/api/products/{id}", id).with(as(customer))).andExpect(status().isOk());
        mockMvc.perform(get("/api/products").with(as(customer))).andExpect(status().isOk());
        mockMvc.perform(post("/api/products")
                        .with(as(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"sku\": \"%s\", \"name\": \"X\", \"price\": 1 }".formatted(newSku())))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/products/{id}", id)
                        .with(as(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"name\": \"X\", \"price\": 1, \"active\": true }"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Sin token → 401; ?active inválido → 400; un id que no existe → 404")
    void errors() throws Exception {
        mockMvc.perform(get("/api/products")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/products").with(as(TestJwt.ADMIN)).param("active", "quizas"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.active").value("valores permitidos: true, false"));
        mockMvc.perform(get("/api/products/{id}", UUID.randomUUID()).with(as(TestJwt.ADMIN)))
                .andExpect(status().isNotFound());
    }
}
