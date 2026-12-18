package com.example.app.support;

import com.example.app.shared.config.MethodSecurityConfig;
import com.example.app.shared.config.PaginationProperties;
import com.example.app.shared.config.SecurityConfig;
import com.example.app.shared.config.SecurityProperties;
import com.example.app.shared.security.UserAccountProvider;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AliasFor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Un test de controller: solo Spring MVC y los controllers indicados, con la seguridad de verdad
 * (SecurityConfig y los @PreAuthorize de cada ruta) y los tokens de los tests (TestJwt). El service se simula en cada test
 * con @MockitoBean.
 *
 * Un test por capas no carga toda la aplicación, así que esta anotación le da lo que la aplicación
 * completa obtiene sola:
 *   - Las propiedades de la seguridad y de la paginación. En la aplicación las registra el
 *     @ConfigurationPropertiesScan de Application, que @WebMvcTest no aplica.
 *   - Un UserAccountProvider simulado. La seguridad HTTP lo necesita, pero con TestJwt.withRoles
 *     no se usa.
 *
 * Así el código de la aplicación no tiene nada que exista solo para los tests. Se pone en lugar de
 * @WebMvcTest, con el controller que se prueba: por ejemplo, @ControllerTest(OrderController.class).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@WebMvcTest
@Import({SecurityConfig.class, MethodSecurityConfig.class, TestJwt.class})
@EnableConfigurationProperties({SecurityProperties.class, PaginationProperties.class})
@MockitoBean(types = UserAccountProvider.class)
public @interface ControllerTest {

    /** Los controllers que se prueban. */
    @AliasFor(annotation = WebMvcTest.class, attribute = "controllers")
    Class<?>[] value();
}
