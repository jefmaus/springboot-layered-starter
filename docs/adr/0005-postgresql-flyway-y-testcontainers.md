# ADR 0005: PostgreSQL, Flyway y Testcontainers

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto

Hasta la fase 2, la plantilla usaba H2 en memoria con `ddl-auto: create-drop`:

- el esquema lo inventaba Hibernate en cada arranque, sin historial ni revisión;
- los tests probaban contra un motor distinto del de producción (tipos, SQL, bloqueos);
- el ADR 0002 prometía que solo se ordena por columnas con índice, pero no había dónde declararlos.

Además, el ADR 0003 dejó pendientes para esta fase los perfiles `test` y `prod`.

## Decisión

1. **PostgreSQL 19** (imagen `postgres:19-alpine`). Desarrollo (`compose.yaml`) y tests
   (`PostgresTestcontainer.IMAGE`) usan la misma imagen, y `ComposeImageTest` falla si dejan de
   coincidir.
   - Flyway 12.4 escribe un aviso al arrancar: "PostgreSQL 19.0 … is newer than the version Flyway
     has been verified with". Es solo un aviso, y desaparecerá cuando Spring Boot traiga un Flyway
     más nuevo.
   - Si algo fallara de verdad, volver a `postgres:18-alpine` es cambiar esas dos líneas.
2. **El esquema lo controla Flyway** (`src/main/resources/db/migration`), y Hibernate solo lo valida
   (`ddl-auto: validate`). Si una entity no coincide con las tablas, la aplicación no arranca.
   - **Nombre:** `V<n>__<funcionalidad>_<qué>.sql`, con `n` secuencial.
     `spring.flyway.validate-migration-naming` hace fallar el arranque si un archivo está mal
     nombrado. Si dos ramas usan el mismo número, Flyway falla en los tests, y la segunda en
     integrarse renumera.
   - **Una migración aplicada nunca se edita.** Flyway guarda su checksum y falla si cambia, así que
     cada cambio va en una migración nueva. `clean` se queda desactivado (es el valor por defecto).
   - **Para escribir una migración**, se puede generar como referencia el DDL que espera Hibernate
     (con `spring.jpa.properties.jakarta.persistence.schema-generation.scripts.action=create`
     contra un PostgreSQL) y después escribirla a mano, con nombres de restricción legibles:
     `pk_`, `fk_`, `ck_` e `ix_`.
3. **En SQL solo va la forma de los datos:** tipos, `NOT NULL`, claves e índices. Las reglas de
   negocio (cantidad > 0, transiciones de estado) viven en el model y no se repiten como `CHECK`.
   **Cada campo ordenable o filtrable de un listado tiene su índice.**
4. **Producción es la configuración base.** La conexión llega por las variables estándar
   `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD`. Si faltan,
   la aplicación no arranca y lo dice ("'url' attribute is not specified").
   - **No se crean los perfiles `test` ni `prod`:** estarían vacíos. Esto reemplaza el punto 6 del
     ADR 0003.
5. **En desarrollo, `compose.yaml` se usa a mano:** primero `docker compose up -d`, y después
   `./mvnw spring-boot:run`.
   - El puerto se publica solo en `127.0.0.1`, para no exponer la base a la red local.
   - Las credenciales `app`/`app` son solo de ese contenedor.
   - `POSTGRES_PORT` permite cambiar el puerto.
   - Los datos se conservan en un volumen, y por eso los cargadores de datos de ejemplo son
     idempotentes.
6. **Los tests usan PostgreSQL real con Testcontainers, y se quita H2.**
   - Hay un solo contenedor por ejecución: un campo `static` que se entrega a todos los contextos
     de Spring con `@ServiceConnection`. Cada test de base de datos lo importa con
     `@Import(PostgresTestcontainer.class)`. Flyway crea el esquema igual que en producción.
   - **Aislamiento con una base compartida:**
     - los tests de repository empiezan con un `@Sql` que vacía sus tablas *dentro de la
       transacción del test*, que se revierte al final;
     - los tests de integración crean datos propios (un `customerId` único) y nunca cuentan la
       tabla entera.

## Alternativas consideradas

- **H2 en los tests.** Es más rápido y no necesita Docker, pero al ser otro motor da falsos verdes
  y obliga a mantener dos dialectos.
- **`ddl-auto: update`.** No deja historial, no borra ni renombra columnas y es arriesgado en
  producción.
- **Liquibase.** Es más potente (rollback, formatos XML/YAML), pero el SQL plano de Flyway es más
  fácil de leer y de escribir, también para una IA.
- **`spring-boot-docker-compose`, que levanta la base sola.** Ahorra un paso, pero es menos
  explícito. Se prefirió el paso manual.
- **Un contenedor por contexto de Spring.** Aísla del todo, pero multiplica el tiempo del build.
- **Versiones con fecha y hora** (`V20261210_1430__…`). Evitan que dos ramas elijan el mismo
  número, pero pueden aplicarse fuera de orden en entornos compartidos.

## Consecuencias

- `./mvnw verify` necesita Docker encendido. Hoy tarda unos 45 s y levanta 1 contenedor.
- La CI (fase 6) necesita Docker en el runner.
- Cada funcionalidad nueva trae su migración, con sus índices.
- La fase 4 (usuarios y roles) empieza con `V2__security_…`.
