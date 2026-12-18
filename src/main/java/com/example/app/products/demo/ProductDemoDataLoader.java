package com.example.app.products.demo;

import com.example.app.products.dto.CreateProductRequest;
import com.example.app.products.dto.UpdateProductRequest;
import com.example.app.products.service.ProductService;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.security.RunAs;
import java.math.BigDecimal;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Capa: demo. Datos de ejemplo del catálogo (solo con app.products.demo-data.enabled,
 * encendido en el perfil dev).
 *
 * Idempotente: si ya hay productos no hace nada, porque la base de desarrollo conserva los datos
 * entre arranques. Pasa por ProductService como un ADMIN (RunAs.system), así que
 * aplica las mismas reglas que el API.
 *
 * Corre antes que OrderDemoDataLoader (por el @Order(1)), que pide estos productos por SKU.
 */
@Component
@Order(1)
@ConditionalOnBooleanProperty("app.products.demo-data.enabled")
public class ProductDemoDataLoader implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ProductDemoDataLoader.class);

    private final ProductService productService;

    public ProductDemoDataLoader(ProductService productService) {
        this.productService = productService;
    }

    @Override
    public void run(String... args) {
        RunAs.system(() -> {
            if (productService.findProducts(null, PageQuery.of(0, 1)).totalElements() > 0) {
                log.info("[DEMO] Los productos de ejemplo ya existen: no se crean otra vez");
                return;
            }
            create("SKU-LAPTOP", "Portátil 14\"", "1299.90");
            create("SKU-MOUSE", "Ratón inalámbrico", "24.50");
            create("SKU-KEYBOARD", "Teclado mecánico", "89.00");
            create("SKU-BOOK", "Libro: Patterns of Enterprise Application Architecture", "54.99");
            // Uno retirado del catálogo, para ver el filtro ?active=false y el 422 al pedirlo
            String cable = create("SKU-CABLE-VGA", "Cable VGA", "4.99");
            productService.updateProduct(
                    UUID.fromString(cable), new UpdateProductRequest("Cable VGA", new BigDecimal("4.99"), false));
            log.info("[DEMO] Catálogo de ejemplo creado: 4 productos activos y 1 retirado");
        });
    }

    private String create(String sku, String name, String price) {
        return productService
                .createProduct(new CreateProductRequest(sku, name, new BigDecimal(price)))
                .id();
    }
}
