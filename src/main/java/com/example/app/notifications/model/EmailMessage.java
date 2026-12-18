package com.example.app.notifications.model;

import com.example.app.shared.exception.BusinessException;

/**
 * Capa: model (Java puro). Un email listo para enviar, sin saber cómo se envía.
 *
 * Lo arma EmailMapper y lo envía la implementación de client.EmailClient que esté
 * activa (un proveedor por HTTP, o solo el log). toString() no incluye el destinatario:
 * así un log descuidado no filtra datos personales.
 */
public record EmailMessage(String to, String subject, String text) {

    public EmailMessage {
        if (to == null || to.isBlank() || !to.contains("@")) {
            throw new BusinessException("El email necesita un destinatario válido");
        }
        if (subject == null || subject.isBlank()) {
            throw new BusinessException("El email necesita un asunto");
        }
        if (text == null || text.isBlank()) {
            throw new BusinessException("El email necesita un texto");
        }
    }

    @Override
    public String toString() {
        return "EmailMessage[subject=%s]".formatted(subject);
    }
}
