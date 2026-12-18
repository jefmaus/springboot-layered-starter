package com.example.app.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Da a cada petición un identificador que aparece en todas sus líneas de log (campo
 * requestId del JSON) y en la cabecera X-Request-Id de la respuesta. Cuando alguien
 * reporta un error, ese id lleva directo a lo que pasó, sin buscar por hora ni por usuario.
 *
 * Si la petición ya trae un X-Request-Id (lo pone el balanceador o el API gateway), se
 * respeta para seguir la petición de punta a punta. Solo se acepta si tiene una forma razonable: un
 * valor arbitrario podría inyectar texto en los logs.
 *
 * Va antes que todo, también antes que Spring Security, para que los 401 y los eventos de
 * security.audit lleven su id. El MDC no pasa a otros hilos: un listener de eventos no
 * tiene requestId.
 *
 * Cuando haya varios servicios que se llamen entre sí, Micrometer Tracing con OpenTelemetry
 * reemplaza a este filtro: propaga un traceId entre servicios (ADR 0008).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";

    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String incoming = request.getHeader(HEADER);
        String requestId = incoming != null && VALID.matcher(incoming).matches()
                ? incoming
                : UUID.randomUUID().toString();
        MDC.put(MDC_KEY, requestId);
        response.setHeader(HEADER, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }
}
