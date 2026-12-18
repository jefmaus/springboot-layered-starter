package com.example.app.shared.repository.jpa;

import com.example.app.shared.security.SecurityAuditorAware;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Capa: repository (configuración JPA compartida). Enciende la auditoría de Spring Data JPA, que
 * llena las columnas de AuditedEntity (created_by, updated_by y updated_at) al guardar.
 *
 * Es configuración de persistencia: vive aquí, con el resto de lo que es JPA, y no en Application.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(auditorAwareRef = "auditorAware", dateTimeProviderRef = "auditingDateTimeProvider")
public class JpaAuditingConfig {

    @Bean
    public AuditorAware<String> auditorAware() {
        return new SecurityAuditorAware();
    }

    /** Microsegundos: la precisión que guarda PostgreSQL, como el resto de fechas. */
    @Bean
    public DateTimeProvider auditingDateTimeProvider() {
        return () -> Optional.of(Instant.now().truncatedTo(ChronoUnit.MICROS));
    }
}
