package com.example.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Arranque de Spring Boot.
 *
 * Vive en el paquete raíz para que el escaneo de componentes encuentre todo lo que cuelga de
 * él. El proyecto está organizado por funcionalidad, y dentro de cada una por capas.
 * Las reglas las vigila ArchitectureTest (ArchUnit) en cada build.
 *
 *  com.example.app
 *   ├── Application
 *   ├── orders/             → una funcionalidad (la de referencia)
 *   │    ├── api            → lo único que ven las demás: interfaces, records y eventos
 *   │    ├── controller     → recibe HTTP y devuelve JSON (@RestController)
 *   │    ├── dto            → la forma del JSON que entra y sale (records)
 *   │    ├── service        → orquesta, abre la transacción y comprueba de quién es cada recurso
 *   │    │    └── impl      → implementaciones de interfaces con varias formas posibles
 *   │    ├── model          → las reglas de negocio y las vistas de los listados (*Summary), Java puro
 *   │    ├── exception      → excepciones de la funcionalidad (Java puro)
 *   │    ├── mapper         → traduce dto ⇄ model
 *   │    ├── repository     → contrato de acceso a datos (interfaz, Java puro)
 *   │    │    └── jpa       → su implementación (Spring Data JPA)
 *   │    ├── entity         → las tablas (@Entity)
 *   │    ├── config         → propiedades de la funcionalidad (*Properties)
 *   │    ├── demo           → datos de ejemplo al arrancar, solo en dev (CommandLineRunner)
 *   │    └── job            → tareas programadas (SchedulingConfigurer)
 *   ├── products/           → el catálogo: de aquí sale el precio de cada orden
 *   ├── notifications/      → emails cuando una orden cambia
 *   │    ├── listener       → reacciona a eventos de otra funcionalidad
 *   │    └── client         → contrato con un servicio externo; http y log lo implementan
 *   ├── users/              → usuarios, roles y login (usuario y contraseña → JWT)
 *   └── shared/             → lo común; no conoce ninguna funcionalidad
 *        ├── model          → value objects reutilizables (Money, Role)
 *        ├── pagination     → PageQuery, PageResult y SortOrder (Java puro)
 *        ├── exception      → las bases de 400, 403, 404, 409, 422 y 502 (ApplicationException)
 *        ├── web            → GlobalExceptionHandler (ProblemDetail) y RequestIdFilter
 *        ├── security       → el usuario de la petición, RunAs y SecurityEvents
 *        ├── entity         → columnas de auditoría (AuditedEntity)
 *        ├── repository.jpa → paginación y auditoría con Spring Data
 *        ├── job            → reintenta los eventos que fallaron
 *        └── config         → configuración transversal (seguridad, OpenAPI, eventos)
 *
 * Con @ConfigurationPropertiesScan, Spring registra todos los records @ConfigurationProperties
 * (los *Properties de cada config): ninguna funcionalidad necesita una clase @Configuration solo
 * para activarlos (ADR 0011).
 *
 * Con @EnableScheduling se encienden las tareas programadas. Cada tarea vive en el paquete job de
 * su funcionalidad, se registra a sí misma (SchedulingConfigurer) con los intervalos de sus
 * propiedades y se apaga con una propiedad (@ConditionalOnBooleanProperty). Con varias
 * instancias, cada una ejecuta sus tareas: las de la plantilla lo soportan (el bloqueo optimista
 * impide aplicar dos veces el mismo cambio); una que no deba correr en paralelo necesita un
 * bloqueo distribuido, como ShedLock (ADR 0007).
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class Application {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
