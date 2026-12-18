---
name: new-feature
description: Agrega una funcionalidad nueva a este backend Spring Boot (un paquete por funcionalidad con model, repository, migración Flyway, service con permisos, controller, tests y documentación), siguiendo la arquitectura y las reglas de CLAUDE.md. Úsala cuando pidan crear un módulo, recurso, entidad, CRUD o endpoint nuevo de negocio, o un listado paginado de algo que todavía no existe.
---

# Funcionalidad nueva

Pedido: $ARGUMENTS

La arquitectura, las reglas y la receta completa están en `CLAUDE.md` («Receta: agregar una
funcionalidad nueva» y «Receta: listado paginado»). Esta skill es el orden de trabajo y la lista de
lo que se olvida. **Las reglas de ArchUnit no se cambian para que el código pase: se arregla el
código** (solo un ADR cambia una regla).

## 1. Entender y decidir

Antes de escribir código, deja claro (y dilo en tu respuesta):

- **El agregado:** nombre en inglés y singular (`Customer`), sus campos con tipos (ids tipados,
  `Money`, enums, `Instant`) y cuáles son obligatorios.
- **Las reglas de negocio:** qué valida al crearse, qué transiciones de estado permite y qué
  está prohibido. Van en el model, no en el service.
- **Quién puede qué:** una tabla de métodos del service × roles (`ADMIN`, `CUSTOMER`, `CONSULTANT`),
  como la de `OrderService`. Si cada usuario solo ve lo suyo, el dueño sale del token
  (`currentUser.get().id()`) y lo ajeno responde 404.
- **El listado:** filtros, campos ordenables y el orden por defecto. Todo listado es paginado.
- **La relación con otras funcionalidades:** si necesita datos de otra, por una interfaz de su
  `api`; si otra tiene que enterarse de algo, con un evento de la `api` de esta (ADR 0007).

Pregunta solo lo que cambia el diseño y no se puede deducir (por ejemplo, quién puede borrar). Lo
demás, decídelo con los criterios de `CLAUDE.md` y dilo.

## 2. Leer los modelos antes de copiar

`orders` es la funcionalidad de referencia. Lee el equivalente de cada archivo antes de escribir el
tuyo:

| Necesito | Modelo |
|---|---|
| Agregado con `create`/`restore` y reglas | `src/main/java/com/example/app/orders/model/Order.java` |
| Id tipado | `src/main/java/com/example/app/orders/model/OrderId.java` |
| Excepciones | `src/main/java/com/example/app/orders/exception/` |
| Contrato del repository y listado | `src/main/java/com/example/app/orders/repository/OrderRepository.java` |
| Implementación JPA, `SORTABLE_FIELDS` y traducción de errores | `src/main/java/com/example/app/orders/repository/jpa/` |
| Entity con auditoría y `@Version` | `src/main/java/com/example/app/orders/entity/OrderEntity.java` |
| Service con dueño y filtro forzado (y `@PreAuthorize` solo en lo que llama la tarea) | `src/main/java/com/example/app/orders/service/OrderService.java` |
| Controller (`@PreAuthorize` por ruta, 201 + Location, `PageQuery`) | `src/main/java/com/example/app/orders/controller/OrderController.java` |
| CRUD sencillo de administración | `src/main/java/com/example/app/products/` |
| Migración | `src/main/resources/db/migration/` (la última, para el número siguiente) |

## 3. Escribir, en este orden

Para una funcionalidad `customers` (paquete `com.example.app.customers`):

1. `model/`: `Customer` (`create` valida, `restore` no, sin setters, `equals` por id),
   `CustomerId` y sus enums o value objects.
2. `exception/`: `CustomerNotFoundException extends NotFoundException` (con `title()` y
   `properties()`), y las que hagan falta heredando de `ConflictException` o `BusinessException`.
3. `repository/CustomerRepository`: interfaz en Java puro, solo con lo que usa el service.
4. **Migración nueva** `V<n>__customers_create_tables.sql`, con `n` = el siguiente número:
   - claves y restricciones con nombre (`pk_`, `fk_`, `uk_`, `ck_`, `ix_`);
   - las columnas de auditoría `created_by`, `updated_by` y `updated_at`, más `version`;
   - **un índice por cada campo filtrable u ordenable**.

   Nunca edites una migración que ya existe.
5. `entity/CustomerEntity`: extiende `AuditedEntity`, constructor `protected` vacío, `@Version`.
6. `repository/jpa/`: `SpringDataCustomerRepository`, `CustomerEntityMapper`, `CustomerSummaryRow`
   y `JpaCustomerRepository` (con `save` + `saveAndFlush`, que traduce
   `OptimisticLockingFailureException` a `shared.exception.ConcurrentUpdateException` y
   `DataIntegrityViolationException` a una excepción propia).
7. `model/CustomerSummary` y `model/CustomerSummaryFilter` (records), si hay listado.
8. `dto/`: records con Bean Validation y mensajes en español; `mapper/CustomerMapper` (clase
   `final` con métodos `static`).
9. `service/CustomerService`:
   - `@PreAuthorize` solo en los métodos que llama una tarea o un listener, o si la clase implementa
     una `api` (lo que entra por HTTP lo protege el controller);
   - `@Transactional`, o `@Transactional(readOnly = true)` en las consultas;
   - recibe y devuelve DTOs;
   - las fechas con `Instant` truncado a microsegundos.
10. `controller/CustomerController`: `/api/customers`, `@Valid`, `201 Created` con `Location`.
    **`@PreAuthorize` en cada método** (si falta, el build falla). Sin reglas ni transacciones.
11. Si aplica:
    - `config/` con propiedades (`app.customers.*`, un record validado; lo registra
      `@ConfigurationPropertiesScan`, sin clase `@Configuration` vacía);
    - `demo/` con los datos de ejemplo al arrancar, idempotentes y con `RunAs`;
    - `api/` si otra funcionalidad necesita algo de esta;
    - `listener/`, `client/` o `job/` (ver `notifications` y `orders/job`).

## 4. Tests (en `src/test/java/...`, mismo paquete)

- `model/`: cada regla, con JUnit puro.
- `service/`: Mockito, con `CurrentUser` simulado para las reglas por recurso.
- `controller/`: `@ControllerTest(CustomerController.class)` y `@MockitoBean` del service; las
  peticiones llevan `.with(TestJwt.withRoles(Role.ADMIN))` y el 403 un rol que no puede. Cubre
  201/200/400/401/403/404/409/422.
- `repository/jpa/`: `@DataJpaTest` + `@Import({JpaCustomerRepository.class, JpaAuditingConfig.class,
  PostgresTestcontainer.class})` + `@WithMockUser` + `@Sql` que vacía las tablas. Prueba los
  filtros, el orden por defecto, el orden por un nombre del API, un campo no permitido (400) y la
  versión vieja (409).
- Integración: `@IntegrationTest` con tokens de verdad (`TestJwt.as(...)`), rol por rol, como
  `OrderSecurityIntegrationTest`. Usa datos con un identificador único y nunca cuentes la tabla
  entera: la base es compartida.

## 5. Documentar

- `requests.http`: el camino feliz y un ejemplo de cada error y de cada permiso denegado.
- `CLAUDE.md`: el árbol de paquetes, solo si la funcionalidad agrega algo distinto de `orders`.
- `README.md`: la tabla de roles, si cambian los permisos.
- Un ADR nuevo en `docs/adr/` si te desvías de una convención o de una regla.

## 6. Verificar

```bash
./mvnw spotless:apply
./mvnw verify
```

`verify` debe terminar en verde: tests, ArchUnit, Spotless y cobertura (≥ 80 %). Necesita Docker.
Si falla una regla de ArchUnit, lee su `because`: dice qué arreglar.

## Errores frecuentes

- Un endpoint sin `@PreAuthorize`, o con un rol que no existe en `Role`.
- `@PreAuthorize` en un método de service que solo se llama por HTTP (va en el controller), o sin él
  en uno que llama una tarea o un listener.
- Una regla de negocio (`if (status == ...)`) en el service en lugar de en el model.
- Recibir el dueño de un recurso en el cuerpo de la petición en lugar de sacarlo del token.
- Responder 403 por un recurso ajeno: es **404**. Solo pedir lo ajeno de forma explícita
  (`?customerId=otro`) es 403.
- Usar `@Value`: las propiedades son un record `@ConfigurationProperties` + `@Validated`.
- Importar algo de otra funcionalidad que no esté en su `api`.
- Un campo ordenable sin índice, o `version` entre los ordenables.
- Escribir emails o tokens en un log, o en un `toString()` que se pueda registrar.
- Hacer en un listener un efecto que no tolera duplicados: la entrega es al menos una vez.
- Agregar algo al código solo para un test (un getter, `@EnableConfigurationProperties`, quitar un
  `private`): el test usa lo público (`properties()` de una excepción) o prepara lo que necesita.
- Escribir Javadoc con `{@code}`, `{@link}`, HTML o `@param`/`@return`: va en texto plano, y
  ninguna línea empieza por `@`.
- Guardar el id de otra funcionalidad como texto: es `UUID`, sin clave foránea.
- Un controller fuera de `/api`: `SecurityConfig` niega esa ruta (403), aunque haya token.
- Poner los roles de un endpoint en `SecurityConfig`: van en el `@PreAuthorize` de su controller.
