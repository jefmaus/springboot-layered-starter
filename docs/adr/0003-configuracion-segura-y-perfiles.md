# ADR 0003: configuración segura por defecto, perfiles y propiedades tipadas

- **Estado:** aceptada. El punto 6 lo reemplaza el [ADR 0005](0005-postgresql-flyway-y-testcontainers.md).
- **Fecha:** 2026-12-10

## Contexto

En la fase 1, `application.yml` tenía todo encendido: la consola H2, Swagger y los datos de ejemplo.
Si el jar llegara a producción sin perfil, expondría:

- una consola que ejecuta cualquier SQL;
- la documentación completa del API.

Además, las propiedades propias se leían sueltas (`app.demo-data.enabled`): sin validación, sin
autocompletado en el IDE y sin un lugar claro donde buscarlas.

## Decisión

1. **`application.yml` es la base segura, apta para producción.** Todo lo de desarrollo está apagado
   en ella: la consola H2, OpenAPI y Swagger UI, los datos de ejemplo y el log de SQL.
2. **`application-dev.yml` contiene solo lo que cambia en desarrollo.**
   - `./mvnw spring-boot:run` activa `dev` (lo configura el plugin en el `pom.xml`).
   - Desde el IDE, se arranca con `SPRING_PROFILES_ACTIVE=dev`.
3. **Los tests usan la base, como producción.**
   - `SecureDefaultsIntegrationTest` falla si alguien enciende en la base algo de desarrollo.
   - `DevProfileIntegrationTest` comprueba que `dev` sí lo enciende.
4. **Las propiedades propias van bajo `app.*`** (las transversales) **o `app.<funcionalidad>.*`**.
   - Se leen con records `@ConfigurationProperties` + `@Validated` que viven en un paquete
     `config`.
   - **`@Value` está prohibido**, y ArchUnit lo vigila.
   - Un valor mal puesto impide arrancar la aplicación, y el mensaje dice cuál es.
   - Los records se pueden probar con `ApplicationContextRunner`.
   - `spring-boot-configuration-processor` genera los metadatos para el autocompletado del IDE.
   - Las propiedades que solo usa un `@ConditionalOnBooleanProperty` se documentan a mano en
     `META-INF/additional-spring-configuration-metadata.json`.
5. **Cada configuración registra las propiedades que usa** con `@EnableConfigurationProperties`.
   (Ampliado en [ADR 0011](0011-capa-demo-y-registro-de-propiedades.md): las propiedades que no usa
   ninguna `@Configuration` las registra `@ConfigurationPropertiesScan`, sin clases vacías.)
   Así, un test de slice que carga esa configuración (por ejemplo, `@WebMvcTest` con
   `PaginationWebConfig`) también tiene las propiedades.
6. ~~**Los perfiles `test` y `prod` se crean en la fase 3**, cuando tengan contenido real
   (Testcontainers, y credenciales por variables de entorno).~~ **Reemplazado por el ADR 0005:**
   no hacen falta, porque producción es la base (con `SPRING_DATASOURCE_*`) y los tests reciben
   la conexión de Testcontainers.

## Alternativas consideradas

- **Una base cómoda y un perfil `prod` que apague lo de desarrollo.** Si alguien olvida activar el
  perfil, producción queda expuesta. Ante un olvido, lo que debe quedar es lo seguro.
- **`@Value`.** No valida ni agrupa, los errores aparecen tarde (o nunca) y es difícil de probar.

## Consecuencias

- En local se arranca con `spring-boot:run` o con el perfil configurado en el IDE. El README lo
  explica.
- Una funcionalidad nueva con datos de ejemplo usa `app.<funcionalidad>.demo-data.enabled`, apagado
  en la base y encendido en `dev`.
