package com.example.app.notifications.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.shared.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EmailMessageTest {

    @Test
    @DisplayName("Necesita destinatario con @, asunto y texto")
    void requiredFields() {
        assertThatThrownBy(() -> new EmailMessage("sin-arroba", "A", "B")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> new EmailMessage(null, "A", "B")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> new EmailMessage("a@b.c", " ", "B")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> new EmailMessage("a@b.c", "A", null)).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("toString no incluye el destinatario: un log descuidado no filtra el email")
    void toStringHidesRecipient() {
        assertThat(new EmailMessage("ana@example.com", "Asunto", "Texto").toString())
                .contains("Asunto")
                .doesNotContain("ana@example.com");
    }
}
