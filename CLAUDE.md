# CLAUDE.md — springboot-layered-starter

<!-- plantilla:inicio -->
Plantilla base para backends Spring Boot de tamaño mediano o grande. Al empezar un proyecto nuevo
desde aquí, **sigue esta arquitectura y estas convenciones sin preguntar**; si algo no encaja,
proponlo como un ADR nuevo en `docs/adr/` antes de desviarte.

**Un proyecto nuevo se crea con `java scripts/InitProject.java --name <nombre> --package <paquete>`**
(ver README). Copia la plantilla a otra carpeta con su propio nombre y paquete. No se copia la
plantilla a mano.
<!-- plantilla:fin -->
<!-- proyecto: Backend Spring Boot de tamaño mediano o grande. **Sigue esta arquitectura y estas convenciones sin preguntar**; si algo no encaja, proponlo como un ADR nuevo en `docs/adr/` antes de desviarte. -->

## Stack

- Java 25 (LTS), Spring Boot 4.1.2 y Maven (usa el wrapper: `./mvnw`).
- Spring Web MVC, Bean Validation, Spring Data JPA y springdoc-openapi (Swagger UI).
- Entre funcionalidades: Spring Modulith **solo para eventos** (se guardan en `event_publication`
  en la misma transacción y se entregan después del commit). Integraciones HTTP con `RestClient` y
  HTTP Interfaces, timeouts globales y `RetryTemplate` de Spring Framework 7. Ver
  [ADR 0007](docs/adr/0007-comunicacion-entre-funcionalidades-eventos-e-integraciones.md).
- Seguridad: Spring Security 7. **Login propio** (`POST /api/auth/login`: usuario y contraseña
  BCrypt → JWT HS256 firmado por la aplicación, 12 horas por defecto) y validación del token con el OAuth2
  Resource Server de Spring. Los usuarios y sus roles (`ADMIN`, `CUSTOMER`, `CONSULTANT`, varios
  por usuario; tabla `roles`) viven en nuestra base. Ver [ADR 0010](docs/adr/0010-login-propio-con-jwt.md)
  y [ADR 0006](docs/adr/0006-seguridad-auth0-usuarios-y-roles-propios.md) (permisos y auditoría).
- Base de datos: PostgreSQL 19. El esquema lo versiona Flyway (`src/main/resources/db/migration`);
  Hibernate solo lo valida. Ver [ADR 0005](docs/adr/0005-postgresql-flyway-y-testcontainers.md).
- Tests: JUnit 5, AssertJ, Mockito, Spring Boot Test, ArchUnit y Testcontainers (un PostgreSQL
  real en un contenedor). **Hace falta Docker** para los tests y para el entorno de desarrollo
  (la base y Mailpit, el servidor de correo de prueba).
- Calidad en el build: Spotless (Palantir Java Format), JaCoCo (≥ 80 % de líneas) y
  maven-enforcer (Java ≥ 25, Maven ≥ 3.9). Ver [ADR 0004](docs/adr/0004-java-25-y-calidad-en-el-build.md).
- Operación: Actuator (health, info y Prometheus) en el puerto de gestión 8081, logs JSON (ECS) por
  la salida estándar con `requestId`, imagen Docker (`Dockerfile`), CI en GitHub Actions y
  Dependabot. Ver [ADR 0008](docs/adr/0008-observabilidad-imagen-docker-y-ci.md).

## Comandos

| Qué | Comando |
|---|---|
| Build completo: enforcer, tests (incluida la arquitectura), formato y cobertura. Necesita Docker | `./mvnw verify` |
| Formatear el código (si `verify` falla por Spotless) | `./mvnw spotless:apply` |
| Solo las reglas de arquitectura | `./mvnw test -Dtest=ArchitectureTest` |
| Levantar el entorno de desarrollo: PostgreSQL (`127.0.0.1:5432`) y Mailpit (`127.0.0.1:8025`) | `docker compose up -d` |
| Pedir un token en desarrollo (usuarios de prueba, usuario = contraseña: `admin`, `customer`, `consultant`) | `curl -s -H "Content-Type: application/json" -d '{"username":"admin","password":"admin"}' http://localhost:8080/api/auth/login` |
| Parar el entorno de desarrollo (con `-v` también borra los datos) | `docker compose down` |
| Consola SQL de la base de desarrollo | `docker compose exec postgres psql -U app` |
| Arrancar en desarrollo (activa el perfil `dev`; antes, `docker compose up -d`) | `./mvnw spring-boot:run` |
| Arrancar el jar (sin perfil = producción; necesita `SPRING_DATASOURCE_URL`, `_USERNAME` y `_PASSWORD`, y `APP_SECURITY_JWT_SECRET`, de 32 caracteres o más) | `java -jar target/springboot-layered-starter-0.0.1-SNAPSHOT.jar` |
| Swagger UI (solo `dev`; botón «Authorize» para pegar el token) | http://localhost:8080/swagger-ui.html |
| Emails enviados en desarrollo (Mailpit) | http://localhost:8025 |
| Reporte de cobertura | `target/site/jacoco/index.html` (lo genera `verify`) |
| Sondas y métricas (puerto de gestión, sin token; nunca se publica fuera) | http://localhost:8081/actuator/health, `/health/liveness`, `/health/readiness`, `/info`, `/prometheus` |
| Imagen Docker (empaqueta el jar que construyó `verify`) | `./mvnw verify` y luego `docker build -t springboot-layered-starter .` |
| Peticiones de ejemplo (empiezan por el login) | `requests.http`, o en Postman la colección de `postman/` (todos los endpoints, con tests) |

Desde el IDE, levanta la base con `docker compose up -d` y arranca `Application` con la variable
de entorno `SPRING_PROFILES_ACTIVE=dev`.

Antes de dar una tarea por terminada, `./mvnw verify` debe pasar en verde. Si falla solo por
formato, ejecuta `./mvnw spotless:apply` y vuelve a verificar.

## Arquitectura

**Capas organizadas por funcionalidad.** Cada funcionalidad (`orders`, `customers`...) es un
paquete con las mismas capas dentro. `shared` contiene lo común y no conoce ninguna funcionalidad.
La decisión está en [ADR 0001](docs/adr/0001-arquitectura-en-capas-por-funcionalidad.md).

```
com.example.app
├── Application
├── orders/                    ← funcionalidad de REFERENCIA: cópiala como modelo
│   ├── api/                   contrato PÚBLICO: interfaces, records y eventos en Java puro. Lo único que ven las demás
│   ├── controller/            @RestController: HTTP ⇄ DTO y el permiso de cada ruta (@PreAuthorize). Sin reglas ni transacciones
│   ├── dto/                   records con Bean Validation (entrada) y respuestas
│   ├── service/               @Service: orquesta, abre la transacción, comprueba de quién es cada recurso, devuelve DTOs
│   │   └── impl/              implementaciones de interfaces con varias formas posibles (*Impl)
│   ├── model/                 Java puro: reglas de negocio, sin setters, sin Spring ni JPA. También las vistas de los listados (OrderSummary) y sus filtros, como records
│   ├── exception/             excepciones de la funcionalidad (heredan de shared.exception)
│   ├── mapper/                DTO ⇄ model (clases final con métodos static)
│   ├── repository/            INTERFAZ en Java puro que habla en términos del model
│   │   └── jpa/               su implementación: Spring Data, mapper entity ⇄ model y proyecciones (*Row)
│   ├── entity/                @Entity/@Embeddable (hereda de AuditedEntity): solo la forma de la tabla
│   ├── config/                propiedades de la funcionalidad (*Properties, app.<funcionalidad>.*)
│   ├── demo/                  datos de ejemplo al arrancar (CommandLineRunner), solo en dev
│   └── job/                   tareas programadas (SchedulingConfigurer) → service con RunAs.system
├── products/                  catálogo: precio y disponibilidad. api: ProductCatalog
├── notifications/             avisos por email: reacciona a los eventos de orders
│   ├── listener/              @ApplicationModuleListener: evento → service con RunAs.system
│   └── client/                puerto EmailClient (Java puro); http/ (RestClient) y log/ son sus implementaciones
├── users/                     usuarios, roles y login (AuthController → JWT). demo/TestUsersLoader: usuarios de prueba, SOLO dev. api: UserDirectory
└── shared/
    ├── model/                 value objects reutilizables (Money) y Role
    ├── pagination/            PageQuery · PageResult · SortOrder: paginación en Java puro
    ├── exception/             ApplicationException → InvalidRequest (400) · Forbidden (403) · NotFound (404) · Conflict (409) · Business (422) · ExternalService (502). ConcurrentUpdateException (409): el choque de @Version de cualquier funcionalidad
    ├── web/                   GlobalExceptionHandler → ProblemDetail (RFC 9457, también 401 y 403), PageQueryArgumentResolver y RequestIdFilter (X-Request-Id)
    ├── security/              AuthenticatedUser · CurrentUser · RunAs · SecurityEvents · UserAccountProvider (puerto que implementa users)
    ├── entity/                AuditedEntity: created_by, updated_by y updated_at
    ├── repository/jpa/        JpaPaging (PageQuery ⇄ Pageable) y JpaAuditingConfig
    ├── job/                   FailedEventResubmissionJob: reintenta los eventos que fallaron
    └── config/                configuración transversal (seguridad del API y de Actuator, OpenAPI, eventos, scheduling, métricas de eventos) y sus propiedades (app.security, app.pagination, app.events)

src/main/resources
├── application.yml            configuración de PRODUCCIÓN (sin perfil): segura, sin credenciales, Actuator en el 8081 y logs JSON
├── application-dev.yml        lo que cambia en desarrollo (base y Mailpit de compose.yaml, clave de los tokens, Swagger, CORS, datos de ejemplo, logs en texto)
└── db/migration/              migraciones Flyway: V<n>__<funcionalidad>_<qué>.sql

src/test/java/com/example/app/support/
├── PostgresTestcontainer      el PostgreSQL de los tests (uno para todos)
├── TestJwt                    tokens firmados de verdad (HS256), validados con las reglas de producción
├── TestUsers                  da de alta los usuarios de los tests (TestJwt.as lo usa solo)
├── TestProducts               crea productos de prueba (las órdenes los necesitan) y arma el JSON de una orden
├── IntegrationTest            meta-anotación: aplicación completa + PostgreSQL + TestJwt + MockMvc
├── ControllerTest             meta-anotación: test de controller (Spring MVC + SecurityConfig + @PreAuthorize + TestJwt)
└── TestLogs                   los mensajes de log capturados (el log de los tests es JSON, como en producción)
compose.yaml                   PostgreSQL y Mailpit de desarrollo (solo en 127.0.0.1)
Dockerfile · .dockerignore     imagen de producción: empaqueta el jar de verify, en capas y sin root
.github/                       CI (workflows/ci.yml: verify + docker build) y dependabot.yml
.claude/skills/new-feature/    skill /new-feature: la receta de una funcionalidad nueva, paso a paso
```

Flujo de una petición:

- **Login** (`POST /api/auth/login`, la única ruta del API sin token): `AuthController → AuthService →
  AuthenticationManager (contraseña BCrypt) → JwtEncoder` → JWT.
- **Antes de todo, la seguridad:** valida el JWT (firma, caducidad, emisor y `sub`), busca al
  usuario por su `sub` (el nombre de usuario) y carga sus roles de la base. Sin token válido, si el
  usuario no existe o está deshabilitado → 401. Una ruta fuera de `/api` que no se abrió en
  `SecurityConfig` → 403, aunque haya token.
- **Escritura** (y lectura de un agregado):
  `Controller (@PreAuthorize) → Service → (model aplica la regla) → Repository (interfaz) → repository.jpa → Entity → BD`.
- **Listados (camino de solo lectura):**
  `Controller (PageQuery) → Service → Repository.findSummaries → proyección JPQL → OrderSummary (model) → DTO`.
  No carga el agregado, porque no hay regla que aplicar ([ADR 0002](docs/adr/0002-paginacion-y-camino-de-solo-lectura.md)).
- **Consultar otra funcionalidad** (síncrono, en la misma transacción):
  `Service → <otra>.api (interfaz, p. ej. ProductCatalog) → su @Service`.
- **Avisar a otra funcionalidad** (asíncrono): `Service: save + publishEvent(evento de su api)` →
  `event_publication` (misma transacción) → después del commit, en otro hilo:
  `<otra>.listener → su service (RunAs.system) → client → servicio externo`.
- **Tareas programadas:** `job → service (RunAs.system)` ([ADR 0007](docs/adr/0007-comunicacion-entre-funcionalidades-eventos-e-integraciones.md)).

### Reglas (las vigila `src/test/java/com/example/app/architecture/ArchitectureTest.java`)

Si una regla falla, **arregla el código, no la regla**. Solo se cambia una regla con un ADR.

1. **Una funcionalidad solo ve de otra su `api`**, y no hay ciclos entre funcionalidades. Todo lo
   demás (service, model, DTOs...) de otra funcionalidad está prohibido.
2. **`shared` no depende de ninguna funcionalidad.**
3. En la raíz solo está `Application`, y toda clase vive en el paquete de su capa.
4. Capas: el controller solo ve el service, los DTOs y `shared.pagination`; el service no ve
   `repository.jpa`, `entity`, Spring Data ni JPA; la entity solo la ve el repository; `shared.security` solo lo ven config,
   service, web, repository, listener, job y demo. Al listener, al job y al demo no los llama
   nadie (los invoca Spring), y el client solo lo ve el service.
5. El model, las excepciones y `shared.pagination` son Java puro; el model no tiene métodos `set*`.
6. Los DTOs son `record`; las interfaces de Spring Data viven en `repository.jpa`.
7. `@Transactional` solo en el service; la inyección siempre por constructor.
8. Las excepciones de persistencia (`org.springframework.dao`) se traducen en `repository.jpa` a
   excepciones propias.
9. Solo existe un `@RestControllerAdvice` (`shared.web`), y toda excepción propia hereda de
   `ApplicationException`.
10. Las propiedades son records `@ConfigurationProperties` + `@Validated` en un paquete `config`;
    **`@Value` está prohibido**.
11. **Toda puerta de entrada declara quién puede pasar con `@PreAuthorize`** (se deniega por
    defecto, [ADR 0016](docs/adr/0016-permisos-en-cada-puerta-de-entrada.md)): todo método público de un `@RestController`, y en el service solo
    lo que no entra por HTTP (lo que llama una tarea o un listener, y las clases que implementan
    una `api` o un puerto de `shared.security`). Un método de service que solo se llama por HTTP no
    lo lleva: va en su controller. Los roles que nombra (`hasRole('…')`) existen en `Role`.
12. Un solo estilo de permisos: `@Secured` y `@RolesAllowed` están prohibidos.
13. Solo `shared.security` lee `SecurityContextHolder`; el resto pide el usuario a `CurrentUser`.
14. La `api` es Java puro: solo interfaces, records y enums, con tipos de `java..`, de otra `api` o
    de `shared.model`.
15. Los listeners de eventos (`@EventListener`, `@ApplicationModuleListener`) viven en `listener`;
    las tareas programadas (`SchedulingConfigurer`, `@Scheduled`), en `job`.
16. El contrato de un `client` es una interfaz en Java puro; el service no ve sus implementaciones
    (`client.*`) ni `org.springframework.web.client`, y las excepciones HTTP no salen del client.
17. Lo que corre al arrancar (`CommandLineRunner`, `ApplicationRunner`) vive en `demo`: datos de
    ejemplo o de prueba, nunca configuración ([ADR 0011](docs/adr/0011-capa-demo-y-registro-de-propiedades.md)).

## Convenciones

- **Model rico, service delgado.** Las decisiones (`if (status == ...)`) viven en el model
  (`order.confirm()`). El service carga, pide al model que aplique la regla, guarda y devuelve
  un DTO.
- **Creación vs. reconstrucción.** El model tiene `create(...)`, que valida las reglas de
  creación, y `restore(...)`, que usa el mapper de persistencia sin volver a validar.
- **Ids tipados** (`OrderId`) y **value objects** (`Money`) en lugar de primitivos. El id de otra
  funcionalidad se guarda como `UUID` (`customerId`, `productId`) y sin clave foránea: cada
  funcionalidad es dueña de sus tablas.
- **Bloqueo optimista:** `@Version Long version` en la entity. El model la transporta sin usarla, y
  `save` usa `saveAndFlush` para detectar el choque dentro del repository, que lo traduce a
  `shared.exception.ConcurrentUpdateException` (409, la misma para todas las funcionalidades).
- **Consultar otra funcionalidad:** por una interfaz de su `api` (`ProductCatalog`), que
  implementa un `@Service` suyo con `@PreAuthorize` (es una puerta que no pasa por HTTP) y devuelve records de la `api`. Nunca su
  service, su model ni sus DTOs.
- **Avisos y efectos fuera de la transacción** (correos, integraciones): el service publica un
  **evento** de su `api` después de `save` (`OrderService.confirmOrder`). Spring Modulith lo guarda
  en la misma transacción y lo entrega después del commit a un `listener`. Si el aviso falla, la
  operación no se revierte: el evento queda FAILED y `FailedEventResubmissionJob` lo reintenta.
  ([ADR 0007](docs/adr/0007-comunicacion-entre-funcionalidades-eventos-e-integraciones.md))
  - **Entrega al menos una vez: el listener tolera duplicados.**
  - Los eventos son records con nombre en pasado (`OrderConfirmed`), llevan ids y no entities, y
    solo se les **agregan** campos: la clase y su JSON quedan guardados en `event_publication`.
  - El listener usa `@ApplicationModuleListener` (con `propagation = NOT_SUPPORTED` si llama a un
    servicio externo) y llama a su service con `RunAs.system`.
- **Integraciones externas:**
  - La interfaz va en `client` (Java puro, en términos del model) y la implementación en
    `client.http`, con una HTTP Interface (`@HttpExchange`) sobre el `RestClient.Builder` de
    Spring, que ya trae los timeouts de `spring.http.clients.*`.
  - Se reintentan con `RetryTemplate` solo los errores pasajeros (red, 5xx, 429).
  - Los errores salen como una excepción propia que hereda de `ExternalServiceException` (502).
  - La integración se enciende con `app.<funcionalidad>.<integración>.enabled`. En `application.yml`
    está apagada, con una implementación que solo registra en el log.
- **Tareas programadas:**
  - Un `SchedulingConfigurer` en `job`, con el intervalo en propiedades validadas y
    `@ConditionalOnBooleanProperty("app.<funcionalidad>.<tarea>.enabled")`. Están apagadas en
    `@IntegrationTest`, donde se llama al service directamente.
  - Llaman al service con `RunAs.system` y capturan las excepciones.
  - Procesan en lotes, con una transacción por elemento, para que un fallo no frene a los demás.
- **Interfaces:** solo para un contrato entre capas o funcionalidades (`repository`, `client`,
  `api`, los puertos de `shared.security`). Una interfaz con una sola implementación que nadie más
  usa no se crea: Mockito simula clases igual. La clase que podría parecer que «le falta» su
  interfaz lo explica en su Javadoc (`CurrentUser`, `AuthService`). [ADR 0012](docs/adr/0012-simplificaciones.md).
- **Errores:** se lanza una excepción de la funcionalidad que hereda de `NotFoundException`,
  `ConflictException` o `BusinessException` (el choque de versiones no: es
  `ConcurrentUpdateException`, de `shared`) y sobrescribe `title()`, y opcionalmente `detail()` y
  `properties()`. **Nunca** se agrega un handler por funcionalidad. Un parámetro de la URL
  inválido (un filtro, un orden) lanza `InvalidRequestException` (400), con el mismo formato
  `errors: {campo: mensaje}` que los 400 de Bean Validation.
- **Listados:** todo listado es paginado. El controller recibe un `PageQuery` (se llena solo desde
  `?page&size&sort`) y devuelve `PageResult<…Response>`. Se ordena solo por los campos de la lista
  del repository JPA (nombre del API → propiedad de la entity), y `id` desempata siempre. Un valor
  calculado por el model que haga falta mostrar u ordenar en una lista se guarda como columna
  (`total_amount`), que escribe el mapper de entity en cada `save`; al leer, manda el model.
- **Fechas:** `Instant` truncado a microsegundos (la precisión de la base de datos). Las pasa el
  service al model para que los tests puedan fijarlas.
- **Configuración** ([ADR 0003](docs/adr/0003-configuracion-segura-y-perfiles.md)):
  - `application.yml` es la **configuración de producción**: sin Swagger, sin datos de ejemplo y
    **sin credenciales** (la conexión llega por `SPRING_DATASOURCE_URL`, `_USERNAME` y
    `_PASSWORD`). Lo de desarrollo se enciende en `application-dev.yml`. Nunca al revés:
    `SecureDefaultsIntegrationTest` lo vigila. Solo existe el perfil `dev`; no se crean `test` ni
    `prod` mientras no tengan contenido.
  - La clave que firma los tokens también llega por variable de entorno (`APP_SECURITY_JWT_SECRET`,
    32 caracteres o más): sin ella, la aplicación no arranca y lo dice.
  - Propiedades propias: `app.*` las transversales y `app.<funcionalidad>.*` las de cada
    funcionalidad. Se leen con un record `@ConfigurationProperties` + `@Validated` en `config`.
    Lo registra solo `@ConfigurationPropertiesScan` (en `Application`), también cuando lo usa una
    `@Configuration`: no se crea una clase para activarlo ni se repite `@EnableConfigurationProperties`.
    Los tests por capas, que no aplican el escaneo, registran lo que necesitan (`@ControllerTest`)
    ([ADR 0013](docs/adr/0013-codigo-simple-y-los-tests-se-adaptan.md)).
  - `open-in-view: false`.
- **Base de datos y migraciones** ([ADR 0005](docs/adr/0005-postgresql-flyway-y-testcontainers.md)):
  - El esquema solo cambia con una **migración Flyway nueva**:
    `src/main/resources/db/migration/V<n>__<funcionalidad>_<qué>.sql`, con `n` = el siguiente
    número. **Nunca se edita una migración ya aplicada**: Flyway compara checksums y falla.
  - `ddl-auto: validate`: si una entity no coincide con las tablas, la aplicación no arranca.
    Para escribir la migración, genera como referencia el DDL que espera Hibernate (ADR 0005) y
    escríbela a mano con nombres de restricción `pk_`, `fk_`, `uk_`, `ck_` e `ix_`.
  - En SQL va la forma de los datos (tipos, `NOT NULL`, claves e índices). Las reglas de negocio
    se quedan en el model.
  - **Cada campo ordenable o filtrable de un listado tiene índice.**
  - Los datos de ejemplo pasan por el service (no por SQL) y son idempotentes, porque la base de
    desarrollo conserva los datos entre arranques.
- **Seguridad** ([ADR 0010](docs/adr/0010-login-propio-con-jwt.md) y [ADR 0006](docs/adr/0006-seguridad-auth0-usuarios-y-roles-propios.md)):
  - **Quién:** el login propio comprueba usuario y contraseña (hash BCrypt, nunca la contraseña) y
    firma un JWT que vale 12 horas por defecto (`app.security.jwt.ttl`). Los usuarios los crea un
    ADMIN (`POST /api/users`), siempre con contraseña; no hay alta
    automática. Un usuario deshabilitado recibe 401. Contraseña mala y usuario inexistente dan el
    mismo 401.
  - **Usuarios de prueba:** `TestUsersLoader` (`admin/admin`, `customer/customer`,
    `consultant/consultant`) solo con `app.users.test-users.enabled` (encendido en
    `application-dev.yml`). Es solo para probar el backend: se borra antes de producción. Los
    roles los crea la migración de users, no el loader.
  - **Rutas, en `SecurityConfig`:** solo decide qué rutas existen. `/api/**` pide token, unas pocas
    son públicas (el login, Actuator, `/error` y Swagger) y todo lo demás se niega (`denyAll()`),
    aunque haya token. Todo controller vive bajo `/api`; abrir una ruta fuera del API (un webhook,
    por ejemplo) es una decisión explícita en `SecurityConfig` ([ADR 0015](docs/adr/0015-denegar-por-defecto-las-rutas-fuera-del-api.md)).
  - **Permisos por rol, en cada puerta de entrada** ([ADR 0016](docs/adr/0016-permisos-en-cada-puerta-de-entrada.md)):
    `@PreAuthorize("hasRole('ADMIN')")`, `hasAnyRole('ADMIN', 'CUSTOMER')`, o `isAuthenticated()`
    si basta un token válido. Lo que entra por HTTP, en el método del controller, junto a su ruta.
    Lo que no (una tarea, un listener, la `api` que usan otras funcionalidades), en el método del
    service. Si a un método lo llaman el API y una tarea, lleva el permiso en los dos sitios.
    Nunca en `SecurityConfig`: la ruta se escribiría dos veces y, si no coinciden, queda abierta.
  - **Permisos por recurso, en el cuerpo del service:** el usuario sale de `CurrentUser` y la regla
    del model (`order.isOwnedBy(...)`). **Lo ajeno responde 404**, como si no existiera; pedir lo
    ajeno de forma explícita (`?customerId=otro`) lanza `ForbiddenException` (403). En los listados,
    al CUSTOMER se le fuerza el filtro con su id.
  - **El dueño de un recurso sale del token** (`currentUser.get().id()`), nunca del cuerpo de la
    petición.
  - Código que no nace de una petición (datos de ejemplo, tareas, listeners):
    `RunAs.system(...)` o `RunAs.user(...)`. El contexto de seguridad no pasa a otros hilos: dentro de un
    `CompletableFuture`, vuelve a usar `RunAs`.
  - **Auditoría:** las entities heredan de `AuditedEntity` (la migración trae `created_by`,
    `updated_by` y `updated_at`). Los cambios de seguridad se registran con `SecurityEvents`
    (logger `security.audit`) desde el `@Transactional` del service: la línea se escribe después del
    commit. Nunca se escriben tokens ni emails en los logs.
- **Logs y métricas** ([ADR 0008](docs/adr/0008-observabilidad-imagen-docker-y-ci.md)):
  - En producción el log es JSON (ECS) por la salida estándar, sin archivos. Cada línea lleva el
    `requestId` de su petición (`RequestIdFilter`, cabecera `X-Request-Id`). En `dev`, texto y
    `logs/app.log`.
  - Se registra con SLF4J (`LoggerFactory.getLogger`), en español, y con los ids de lo que se
    toca. **Nunca tokens, emails, contraseñas ni datos de pago.** Un `toString()` que se pueda
    registrar no incluye datos personales (ver `EmailMessage`).
  - Una métrica propia se llama `app.<funcionalidad>.<qué>` y sus etiquetas tienen pocos valores
    posibles (un estado, nunca un id). Se registra con un `MeterBinder` en `config` (ver
    `EventPublicationMetrics`).
  - Actuator solo expone `health`, `info` y `prometheus`, en el puerto 8081, que nunca se publica
    fuera. No se expone otro endpoint sin un ADR.
- **Formato:** lo decide Spotless (`./mvnw spotless:apply`), no se discute. `// spotless:off` y
  `// spotless:on` solo para bloques que se leen mejor alineados a mano (la tabla de capas de
  `ArchitectureTest`).
- **Idioma:** el código (clases, métodos, endpoints) va en inglés; los comentarios, los Javadoc y
  los mensajes al usuario van en español.
- Los Javadoc explican el **porqué** (ver `orders` como ejemplo); no repiten lo que dice el código.
  Se escriben en **texto plano**, para leerlos en el código: sin `{@code}`, `{@link}`, etiquetas
  HTML ni `@param`/`@return`/`@throws` (los parámetros y las excepciones se explican con palabras:
  "Lanza X si..."). Una línea del Javadoc nunca empieza por `@`.
- **El código no se adapta a los tests.** Nada existe solo para que un test sea más fácil (un
  getter, una anotación, una visibilidad): el test usa lo público o prepara lo que necesita
  ([ADR 0013](docs/adr/0013-codigo-simple-y-los-tests-se-adaptan.md)).

## Receta: agregar una funcionalidad nueva

Toma `orders` como plantilla. La skill **`/new-feature`** (`.claude/skills/new-feature/SKILL.md`)
sigue esta receta paso a paso. Para una funcionalidad `customers`:

1. `customers/model/`: el agregado (`Customer`, con `create` y `restore`), su id tipado y sus
   enums o value objects. Las reglas lanzan `BusinessException`, o una propia que herede de las
   bases de `shared`.
2. `customers/exception/`: `CustomerNotFoundException extends NotFoundException` (con `title()` y
   `properties()` que devuelve el id). Agrega más excepciones solo si hacen falta.
3. `customers/repository/CustomerRepository`: una interfaz en Java puro con solo los métodos
   que el service necesita.
4. La migración `src/main/resources/db/migration/V<n>__customers_create_tables.sql` (tablas,
   claves, índices y las columnas de auditoría `created_by`, `updated_by` y `updated_at`),
   `customers/entity/CustomerEntity` (`@Entity` que hereda de `AuditedEntity`, constructor
   `protected` vacío, `@Version`) y `customers/repository/jpa/`: `SpringDataCustomerRepository`,
   `CustomerEntityMapper` (entity ⇄ model) y `JpaCustomerRepository implements
   CustomerRepository`, que traduce `OptimisticLockingFailureException` a
   `ConcurrentUpdateException("customer", id, ex)`.
5. `customers/dto/`: records `CreateCustomerRequest` (con validaciones y mensajes en español) y
   `CustomerResponse`. `customers/mapper/CustomerMapper` (DTO ⇄ model).
6. `customers/service/CustomerService`: `@Service`, `@Transactional` (o `readOnly = true` para
   las consultas), recibe y devuelve DTOs. Si cada usuario solo puede tocar lo suyo, compruébalo en el
   cuerpo con `CurrentUser` (lo ajeno → 404). Ver la tabla de permisos de `OrderService`. Solo los
   métodos que llama una tarea o un listener llevan `@PreAuthorize` aquí.
7. `customers/controller/CustomerController`: `/api/customers` con `@Valid`; para crear devuelve
   `201 Created` con `Location`. **Cada método lleva `@PreAuthorize`** con los roles que pueden
   llamarlo (si falta, el build falla).
8. Si hay listado: sigue la receta de abajo.
9. Si necesita propiedades: `customers/config/CustomerProperties` (`app.customers.*`), sin clase
   que lo registre. Si necesita datos de ejemplo: `customers/demo/CustomerDemoDataLoader` con
   `@ConditionalOnBooleanProperty("app.customers.demo-data.enabled")` (apagado en `application.yml`,
   encendido en `application-dev.yml`). El loader es idempotente: si los datos de ejemplo ya
   existen, no hace nada, y llama al service con `RunAs` (ver `OrderDemoDataLoader`).
10. Si se comunica con otras funcionalidades o con el exterior ([ADR 0007](docs/adr/0007-comunicacion-entre-funcionalidades-eventos-e-integraciones.md)):
    - **Otra funcionalidad necesita datos de esta:** `customers/api/` con la interfaz
      (`CustomerDirectory`) y sus records, implementada por un `@Service` en `service/` con
      `@PreAuthorize` (ver `ProductCatalogService`).
    - **Avisa de algo:** un record en pasado en `api/` (`CustomerRegistered`) y
      `events.publishEvent(...)` en el service, después de `save`.
    - **Reacciona a eventos de otra:** `listener/` con `@ApplicationModuleListener` (ver
      `OrderEventsListener`).
    - **Llama a un servicio externo:** `client/` con la interfaz, y `client/http/` con la
      implementación (ver `notifications`).
    - **Tiene una tarea periódica:** `job/` (ver `OrderExpirationJob`).
11. Tests (en el mismo paquete, dentro de `src/test`):
    - `model/`: tests unitarios puros de cada regla.
    - `service/`: Mockito (`@ExtendWith(MockitoExtension.class)`), con `CurrentUser` simulado
      para las reglas por recurso.
    - `controller/`: `@ControllerTest(CustomerController.class)` (Spring MVC con la seguridad de
      verdad, incluidos los `@PreAuthorize` de cada ruta), con `@MockitoBean` del service y
      peticiones con `.with(TestJwt.withRoles(Role.ADMIN))`; el 403, con un rol que no puede. Cubre
      los códigos 201/200/400/401/403/404/409/422.
    - `repository/jpa/`: `@DataJpaTest` +
      `@Import({JpaCustomerRepository.class, JpaAuditingConfig.class, PostgresTestcontainer.class})` +
      `@WithMockUser` (la auditoría necesita a alguien) +
      `@Sql(statements = {"delete from ..."})`, que vacía las tablas dentro de la transacción del
      test (se revierte al final).
    - Flujo completo: `@IntegrationTest` (sin perfil: sin datos de ejemplo), con peticiones
      `.with(TestJwt.as(username))`. `TestJwt.newUsername("ana")` es un nombre nuevo, que
      `TestJwt.as` da de alta como CUSTOMER (`TestUsers`), y `TestJwt.ADMIN` un administrador. Para
      otros roles o para el login, `TestUsers.create(...)`.
    - Seguridad: quién puede y quién no, rol por rol, con tokens de verdad (ver
      `OrderSecurityIntegrationTest`).
    - La base de los tests es **compartida**: los tests de integración crean sus datos con un
      identificador único y filtran por él. Nunca cuentan la tabla entera.
    - Eventos: `@IntegrationTest` con `@MockitoBean` del client externo, y se espera el efecto con
      `verify(..., timeout(5_000))` o Awaitility (ver `OrderNotificationIntegrationTest`).
    - client HTTP: `MockRestServiceServer.bindTo(RestClient.builder())`. Prueba el JSON, los
      reintentos y la traducción de errores (ver `HttpEmailClientTest`).
12. Agrega ejemplos a `requests.http` y a la colección de `postman/`, y ejecuta `./mvnw verify`.

No hace falta tocar `ArchitectureTest`, `GlobalExceptionHandler`, `SecurityConfig` ni nada de
`shared.pagination` o `shared.security`.

## Receta: listado paginado (camino de solo lectura)

Toma `GET /api/orders` como plantilla. Para `GET /api/customers`:

1. `customers/model/`: `CustomerSummary` (record con lo que muestra la lista, con tipos del
   model) y `CustomerSummaryFilter` (record con los filtros; `null` = sin filtro; `none()`).
2. Contrato: `PageResult<CustomerSummary> findSummaries(CustomerSummaryFilter, PageQuery)` en
   `CustomerRepository`. El Javadoc dice el orden por defecto y los campos ordenables.
3. `repository/jpa/CustomerSummaryRow` (record con los tipos de las columnas) y, en
   `SpringDataCustomerRepository`, una `@Query` con `select new …CustomerSummaryRow(…)`, filtros
   `(:x is null or c.x = :x)` y un `countQuery` con los mismos filtros. Recibe `Pageable` y devuelve
   `Page<CustomerSummaryRow>`.
4. `JpaCustomerRepository`: `SORTABLE_FIELDS` (nombre del API → propiedad de la entity; nunca
   `version` ni datos sensibles), `DEFAULT_SORT`, `JpaPaging.toPageable(...)` y
   `JpaPaging.toPageResult(...)` con un `toSummary(row)` privado.
5. En una migración nueva, **un índice por cada campo ordenable o filtrable**. Si la lista muestra
   u ordena por un valor que calcula el model, guárdalo como columna que escribe el mapper de
   entity en cada `save` (como `total_amount`).
6. `dto/CustomerSummaryResponse` y, en `CustomerMapper`, `toSummaryResponse` y
   `toSummaryFilter(...)` (un valor inválido → `InvalidRequestException`).
7. Service: `@Transactional(readOnly = true) PageResult<CustomerSummaryResponse> findCustomers(..., PageQuery page)`
   → `repository.findSummaries(filter, page).map(CustomerMapper::toSummaryResponse)`. Si un rol
   solo puede ver lo suyo, el service le fuerza el filtro (ver `OrderService.findOrders`).
8. Controller: `@GetMapping @PreAuthorize(...) public PageResult<CustomerSummaryResponse> findCustomers(PageQuery page,
   @RequestParam(required = false) ...)`. Los parámetros `page`, `size` y `sort` se llenan y se
   documentan en Swagger solos.
9. Tests: repository (filtros, orden por defecto, orden por un nombre del API, campo no permitido
   → `InvalidRequestException`, totales de la página), controller (los parámetros llegan al service;
   400) e integración (varias páginas; cada rol ve lo que le toca).

<!-- plantilla:inicio -->
## Hoja de ruta de la plantilla

- [x] **Fase 1:** estructura por funcionalidad, `shared` independiente y reglas de ArchUnit.
- [x] **Fase 2:** Java 25, base segura y perfil `dev`, `@ConfigurationProperties` validadas,
  paginación con tipos propios, camino de solo lectura y calidad en el build (Spotless, JaCoCo,
  enforcer). ADRs 0002 a 0004.
- [x] **Fase 3:** PostgreSQL 19, Flyway, `compose.yaml` y Testcontainers. Los perfiles `test` y
  `prod` no hacen falta: producción es la base, con `SPRING_DATASOURCE_*`. ADR 0005.
- [x] **Fase 4:** seguridad. JWT (OAuth2 Resource Server), usuarios y roles en nuestra
  base de datos (`ADMIN`, `CUSTOMER`, `CONSULTANT`, varios por usuario),
  `@PreAuthorize` vigilado por ArchUnit (hoy en cada puerta de entrada, ADR 0016), cada `CUSTOMER` con lo suyo,
  auditoría (columnas y eventos). ADR 0006.
- [x] **Fase 5:**
  - funcionalidades `products` (catálogo: el precio de la orden sale de aquí) y `notifications`
    (emails);
  - comunicación por `api` pública y eventos con outbox (Spring Modulith, solo eventos), con
    reintento de los fallidos;
  - integración HTTP con timeouts y reintentos (Mailpit en desarrollo);
  - caducidad de órdenes con una tarea programada.

  ADR 0007.
- [x] **Fase 6:**
  - Actuator en el puerto 8081 (sondas de liveness y readiness, info, Prometheus) y métrica de
    eventos fallidos;
  - logs JSON (ECS) con `requestId`;
  - `Dockerfile` en capas y sin root;
  - CI en GitHub Actions y Dependabot.

  ADR 0008.
- [x] **Fase 7:**
  - `scripts/InitProject.java`: crea un proyecto nuevo con su nombre y paquete (lo prueba
    `InitProjectTest`);
  - skill `new-feature`.

  ADR 0009.
- [x] **Fase 8:** login propio en lugar de Auth0:
  - `POST /api/auth/login` (contraseña BCrypt → JWT HS256) y `POST /api/users` (ADMIN);
  - tabla `roles`;
  - usuarios de prueba al arrancar, solo en `dev` (`TestUsersLoader`);
  - fuera el emisor falso de `compose.yaml`.

  ADR 0010.
- [x] **Fase 9:** capa `demo` para los datos de ejemplo (fuera de `config`) y propiedades
  registradas con `@ConfigurationPropertiesScan`, sin clases `@Configuration` vacías. ADR 0011.
- [x] **Fase 10:** simplificación, 8 clases menos sin cambiar el comportamiento: una sola
  excepción de concurrencia, el token lo firma `AuthService`, `CurrentUser` es una clase, y fuera
  `PasswordConfig`, `SchedulingConfig` y `ApiDocsProperties`. ADR 0012.
- [x] **Fase 11:** el código no se adapta a los tests:
  - fuera las configuraciones y los getters que solo existían para los tests (`@ControllerTest`
    registra lo que necesitan los tests de controller);
  - `SecurityConfig` sin piezas redundantes y `UserService` con `@Transactional` (`SecurityEvents`
    escribe después del commit);
  - los ids de cliente y producto de una orden como `UUID` y la contraseña obligatoria;
  - Javadoc en texto plano.

  ADR 0013.
- [x] **Fase 12:** una migración por funcionalidad (V1 a V4) con el esquema final, sin la historia
  de cómo se construyó la plantilla (Auth0, columnas agregadas después). ADR 0014.
- [x] **Fase 13:** `SecurityConfig` niega por defecto toda ruta fuera del API (`denyAll()`); los
  roles siguen en `@PreAuthorize`. ADR 0015.
- [x] **Fase 14:** el permiso de cada ruta en su controller, y en el service solo lo que no entra por
  HTTP (tareas, listeners, `api`); ArchUnit lo vigila. ADR 0016.
- [x] **Fase 15:** fuera el paquete `readmodel`: las vistas de los listados (`*Summary`) y sus
  filtros viven en `model`. ADR 0017.
<!-- plantilla:fin -->
