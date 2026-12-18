package com.example.app.notifications.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.app.notifications.client.EmailClient;
import com.example.app.notifications.client.http.HttpEmailClient;
import com.example.app.notifications.client.log.LoggingEmailClient;
import com.example.app.notifications.model.EmailMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Qué EmailClient se usa según la configuración, y que una configuración incompleta no arranca. */
class NotificationPropertiesTest {

    /** En la aplicación las registra @ConfigurationPropertiesScan; aquí se registran a mano. */
    @EnableConfigurationProperties(NotificationProperties.class)
    static class Config {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RestClientAutoConfiguration.class))
            .withUserConfiguration(Config.class, LoggingEmailClient.class, HttpEmailClient.class)
            .withPropertyValues(
                    "app.notifications.email.from=tienda@example.com",
                    "app.notifications.email.retry.max-retries=1",
                    "app.notifications.email.retry.delay=10ms",
                    "app.notifications.email.retry.max-delay=50ms");

    @Test
    @DisplayName("Sin enabled: solo se registra en el log (la opción segura en producción)")
    void disabledByDefault() {
        runner.run(context -> {
            assertThat(context).getBean(EmailClient.class).isInstanceOf(LoggingEmailClient.class);
            context.getBean(EmailClient.class).send(new EmailMessage("ana@example.com", "Asunto", "Texto"));
        });
    }

    @Test
    @DisplayName("enabled con base-url: el client HTTP")
    void enabled() {
        runner.withPropertyValues(
                        "app.notifications.email.enabled=true", "app.notifications.email.base-url=http://mail.test")
                .run(context -> assertThat(context).getBean(EmailClient.class).isInstanceOf(HttpEmailClient.class));
    }

    @Test
    @DisplayName("enabled sin base-url, o un remitente que no es un email → la aplicación no arranca")
    void invalid() {
        runner.withPropertyValues("app.notifications.email.enabled=true")
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("base-url es obligatoria cuando enabled es true"));
        runner.withPropertyValues("app.notifications.email.from=no-es-un-email")
                .run(context ->
                        assertThat(context).hasFailed().getFailure().rootCause().hasMessageContaining("from"));
    }
}
