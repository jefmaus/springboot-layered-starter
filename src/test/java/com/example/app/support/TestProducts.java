package com.example.app.support;

import com.example.app.products.dto.CreateProductRequest;
import com.example.app.products.service.ProductService;
import com.example.app.shared.security.RunAs;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.boot.test.context.TestComponent;

/**
 * Productos de verdad para los tests de integración: una orden solo se puede crear con productos del
 * catálogo. Cada producto tiene un SKU que ningún otro test usa (la base de los tests es compartida).
 *
 * La registra IntegrationTest: basta con @Autowired TestProducts products.
 */
@TestComponent
public class TestProducts {

    private final ProductService productService;

    public TestProducts(ProductService productService) {
        this.productService = productService;
    }

    /** Crea un producto activo, como ADMIN, y devuelve su id. */
    public UUID create(String name, String price) {
        String sku = "T-" + UUID.randomUUID();
        return UUID.fromString(RunAs.system(
                        () -> productService.createProduct(new CreateProductRequest(sku, name, new BigDecimal(price))))
                .id());
    }

    /** Una línea del JSON de POST /api/orders. */
    public static String line(UUID productId, int quantity) {
        return "{ \"productId\": \"%s\", \"quantity\": %d }".formatted(productId, quantity);
    }

    /** El JSON de POST /api/orders con esas líneas (line). */
    public static String order(String... lines) {
        return Arrays.stream(lines).collect(Collectors.joining(", ", "{ \"items\": [ ", " ] }"));
    }
}
