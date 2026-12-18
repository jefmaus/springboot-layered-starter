package com.example.app.shared.web;

import com.example.app.shared.config.PaginationProperties;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Capa: shared.web. Registra PageQueryArgumentResolver en Spring MVC: desde aquí, cualquier
 * controller puede declarar un parámetro PageQuery y recibirlo ya validado.
 */
@Configuration
public class PaginationWebConfig implements WebMvcConfigurer {

    private final PaginationProperties properties;

    public PaginationWebConfig(PaginationProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new PageQueryArgumentResolver(properties));
    }
}
