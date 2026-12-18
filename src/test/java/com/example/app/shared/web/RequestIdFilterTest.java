package com.example.app.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    /** Ejecuta el filtro y devuelve el requestId que vio el resto de la cadena en el MDC. */
    private String run(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
        AtomicReference<String> seen = new AtomicReference<>();
        filter.doFilter(request, response, new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                seen.set(MDC.get(RequestIdFilter.MDC_KEY));
            }
        });
        return seen.get();
    }

    @Test
    @DisplayName("Sin cabecera: genera un id, lo pone en el MDC durante la petición y en la respuesta")
    void generatesId() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        String seen = run(new MockHttpServletRequest(), response);

        assertThat(seen).hasSize(36);
        assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo(seen);
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).as("se limpia al terminar").isNull();
    }

    @Test
    @DisplayName("Respeta el id que trae la petición (lo puso el balanceador), si tiene una forma razonable")
    void keepsValidIncomingId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RequestIdFilter.HEADER, "lb-7f3a9c21.trace_01");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(run(request, response)).isEqualTo("lb-7f3a9c21.trace_01");
        assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo("lb-7f3a9c21.trace_01");
    }

    @Test
    @DisplayName("Un id con saltos de línea, espacios o demasiado largo se reemplaza: no se inyecta texto en los logs")
    void replacesSuspiciousId() throws Exception {
        for (String suspicious : new String[] {"abc\nFAKE LOG LINE", "corto", "x".repeat(65), "con espacios 123"}) {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader(RequestIdFilter.HEADER, suspicious);

            assertThat(run(request, new MockHttpServletResponse()))
                    .isNotEqualTo(suspicious)
                    .hasSize(36);
        }
    }
}
