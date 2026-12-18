package com.example.app.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.app.shared.exception.ExternalServiceException;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;

/** Un servicio externo que falla durante una petición → 502, sin detalles internos en la respuesta. */
class ExternalServiceErrorTest {

    static class PaymentGatewayException extends ExternalServiceException {
        PaymentGatewayException() {
            super("La pasarela respondió 503 en /charges", new IllegalStateException("503"));
        }

        @Override
        public String title() {
            return "Pasarela de pagos no disponible";
        }

        @Override
        public Map<String, Object> properties() {
            return Map.of("provider", "pagos");
        }
    }

    @Test
    @DisplayName("ExternalServiceException → 502 con el título propio y un detalle genérico")
    void badGateway() {
        ProblemDetail problem = new GlobalExceptionHandler().handleExternalService(new PaymentGatewayException());

        assertThat(problem.getStatus()).isEqualTo(502);
        assertThat(problem.getTitle()).isEqualTo("Pasarela de pagos no disponible");
        assertThat(problem.getDetail()).doesNotContain("/charges").contains("Inténtalo de nuevo");
        assertThat(problem.getProperties()).containsEntry("provider", "pagos");
    }
}
