# ADR 0014: Una migración por funcionalidad

- **Estado:** aceptada
- **Fecha:** 2026-12-15

## Contexto

La plantilla tenía ocho migraciones que contaban cómo se construyó, no lo que necesita un proyecto
nuevo:

- `users` nació para Auth0 (`subject`, contraseña opcional) y después pasó al login propio (V2, V6
  y V8);
- las columnas de auditoría de `orders` se agregaron después (V3);
- los ids de cliente y de producto de una orden nacieron como texto y después pasaron a uuid (V7).

Cada proyecto creado desde aquí heredaba esa historia, que no le sirve: no tiene datos que migrar.
Para ver el esquema de una tabla había que leer varias migraciones. La plantilla no tiene una base
en producción, así que su historia se puede reescribir sin perder nada.

## Decisión

Las ocho migraciones se reemplazan por cuatro, una por funcionalidad, con el esquema final:

| Migración | Tablas |
|---|---|
| `V1__shared_create_event_publication.sql` | `event_publication` (Spring Modulith, ADR 0007) |
| `V2__users_create_tables.sql` | `roles` (con sus tres filas), `users` y `user_roles` |
| `V3__products_create_tables.sql` | `products` |
| `V4__orders_create_tables.sql` | `orders` y `order_items` |

- Primero va lo que la aplicación necesita siempre (eventos y usuarios), y después las
  funcionalidades de ejemplo.
- El esquema es el mismo. Se comprobó aplicando las dos versiones en dos bases y comparando tablas,
  columnas, tipos, restricciones, índices y los datos de `roles`. Solo cambian el orden de algunas
  columnas y el nombre que PostgreSQL le da al NOT NULL de `username`, que seguía llamándose
  `users_subject_not_null`.
- La regla del ADR 0005 no cambia: una migración aplicada nunca se edita, y desde aquí cada cambio
  de esquema es una migración nueva (V5, V6...). Juntar migraciones solo vale mientras no haya una
  base que conservar, y se decide con un ADR.

## Consecuencias

- Leer el esquema de una funcionalidad es leer un archivo.
- Una base de desarrollo creada con las migraciones anteriores no arranca: Flyway ve otros
  checksums. Se borra con `docker compose down -v` y se vuelve a crear al arrancar la aplicación.
- Un build anterior deja las migraciones viejas en target/classes, y Flyway falla con «Found more
  than one migration with version 1». Se arregla una vez con `./mvnw clean verify` (y, en el IDE,
  con un rebuild).
- Los tests no cambian: Testcontainers crea una base nueva en cada ejecución.
- Un proyecto ya creado desde la plantilla conserva sus migraciones: no debe copiar estas.
