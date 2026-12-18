package com.example.app.shared.config;

import com.example.app.shared.pagination.PageQuery;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.QueryParameter;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.math.BigDecimal;
import java.util.Arrays;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Capa: config. Documentación OpenAPI.
 *
 * Solo está encendida en el perfil dev (ver springdoc.* en application.yml):
 * Swagger UI en http://localhost:8080/swagger-ui.html.
 *
 * El título y la descripción son constantes: no cambian por entorno, así que no son propiedades
 * (InitProject cambia el nombre al crear un proyecto). La versión sale del build
 * (META-INF/build-info.properties); sin él (al arrancar desde el IDE sin compilar con Maven),
 * dev (ADR 0012).
 */
@Configuration
public class OpenApiConfig {

    static {
        // PageQuery lo construye PageQueryArgumentResolver, no es un cuerpo ni un objeto de la petición:
        // springdoc no debe documentarlo. Sus parámetros reales los añade pageQueryParameters().
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(PageQuery.class);
    }

    /** Nombre del esquema de seguridad en el documento OpenAPI. */
    private static final String BEARER = "bearer-jwt";

    private static final String TITLE = "springboot-layered-starter API";
    private static final String DESCRIPTION =
            "Arquitectura en capas organizada por funcionalidad. Errores en formato ProblemDetail (RFC 9457).";

    /**
     * Declara que todo el API pide Authorization: Bearer <token>. Swagger UI muestra el botón
     * "Authorize": se pega el token de POST /api/auth/login y las peticiones de prueba lo
     * llevan.
     */
    @Bean
    public OpenAPI apiDocs(ObjectProvider<BuildProperties> build) {
        String version = build.getIfAvailable() != null ? build.getIfAvailable().getVersion() : "dev";
        return new OpenAPI()
                .info(new Info().title(TITLE).version(version).description(DESCRIPTION))
                .components(new Components()
                        .addSecuritySchemes(
                                BEARER,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    /** Documenta page, size y sort en todo endpoint que reciba un PageQuery. */
    @Bean
    public OperationCustomizer pageQueryParameters(PaginationProperties pagination) {
        return (operation, handlerMethod) -> {
            boolean paged = Arrays.stream(handlerMethod.getMethodParameters())
                    .anyMatch(p -> PageQuery.class.equals(p.getParameterType()));
            if (!paged) {
                return operation;
            }
            operation.addParametersItem(new QueryParameter()
                    .name("page")
                    .description("Número de página, desde 0")
                    .schema(new IntegerSchema()._default(0).minimum(BigDecimal.ZERO)));
            operation.addParametersItem(new QueryParameter()
                    .name("size")
                    .description("Elementos por página")
                    .schema(new IntegerSchema()
                            ._default(pagination.defaultSize())
                            .minimum(BigDecimal.ONE)
                            .maximum(BigDecimal.valueOf(pagination.maxSize()))));
            operation.addParametersItem(new QueryParameter()
                    .name("sort")
                    .description(
                            "Orden: campo o campo,asc|desc. Se puede repetir. Los campos permitidos dependen del listado.")
                    .schema(new ArraySchema().items(new StringSchema().example("createdAt,desc"))));
            return operation;
        };
    }
}
