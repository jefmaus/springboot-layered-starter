# ADR 0002: paginación con tipos propios y camino de solo lectura

- **Estado:** aceptada. El paquete `readmodel` del punto 4 lo reemplaza el [ADR 0017](0017-vistas-de-solo-lectura-en-el-model.md):
  los records viven en `model`.
- **Fecha:** 2026-12-10

## Contexto

En la fase 1, `GET /api/orders` devolvía **todas** las órdenes **completas**, con sus líneas y sin
límite:

- la memoria y el tiempo de respuesta crecen con la tabla;
- para mostrar una lista se carga el agregado entero, líneas incluidas;
- el cliente no puede filtrar ni ordenar.

Cada funcionalidad nueva va a necesitar listados. Sin un estándar, cada una inventaría el suyo (con
`Pageable` de Spring en el controller en un sitio, con `Page` serializado en otro...) y el API dejaría
de ser uniforme.

## Decisión

1. **Tipos propios en `shared.pagination`, en Java puro:** `PageQuery`, `SortOrder`, `Direction` y
   `PageResult<T>`. Los tipos de Spring Data (`Pageable`, `Page`) se quedan dentro de
   `repository.jpa`, y `shared.repository.jpa.JpaPaging` traduce entre ambos.
   - El contrato del repository sigue siendo Java puro (ADR 0001).
   - El JSON es estable, `{content, page, size, totalElements, totalPages}`, y no depende de la
     versión de Spring Data (el propio Spring Data desaconseja serializar `PageImpl`).
2. **Parámetros iguales en todos los listados:**
   - `page`: empieza en 0.
   - `size`: por defecto `app.pagination.default-size` (20), con un máximo de
     `app.pagination.max-size` (100).
   - `sort=campo[,asc|desc]`: se puede repetir.

   `shared.web.PageQueryArgumentResolver` llena cualquier parámetro `PageQuery` de un controller.
   Si un valor no es válido, responde **400** con `InvalidRequestException`
   (`errors: {campo: mensaje}`), el mismo formato que los 400 de Bean Validation.
3. **Lista de campos ordenables en cada repository JPA.** Cada repository define un mapa que va del
   nombre del API a la propiedad de la entity. Ordenar por un campo que no está en el mapa
   responde 400. Así:
   - no se expone la forma de la tabla;
   - no se puede ordenar por columnas internas (`version`) ni por columnas sin índice;
   - el nombre del API se mantiene aunque cambie la columna.

   Siempre se agrega `id` como desempate. Así las páginas son estables: con valores iguales no hay
   filas repetidas ni saltadas entre una página y la siguiente.
4. **Camino de solo lectura: los listados no cargan el agregado.**
   - El paquete `<funcionalidad>.readmodel` tiene records en Java puro: `OrderSummary` y
     `OrderSummaryFilter`.
   - El repository devuelve `PageResult<OrderSummary>` a partir de una proyección JPQL
     (`select new …Row(…)`), con un `countQuery` explícito que aplica los mismos filtros.
   - Este camino no pasa por el model, porque leer no cambia el estado y no hay ninguna regla que
     aplicar. **Toda escritura sigue pasando por el model.**
5. **Se guarda el total.** La columna `orders.total_amount` es una copia de `Order.total()`, y la
   escribe `OrderEntityMapper` en cada `save`.
   - Así se puede mostrar y ordenar por el total sin cargar las líneas, y sin repetir la fórmula
     en SQL.
   - La copia no se desactualiza mientras toda escritura pase por el repository, porque cada
     `save` la vuelve a escribir.
   - Al leer, el total lo sigue calculando el model: la columna nunca manda, y un test lo
     comprueba.
6. **Los filtros van en un record con campos opcionales** (`null` significa "sin filtro"). En la
   fase 4, la seguridad usará el filtro `customerId` para que un `CUSTOMER` vea solo sus órdenes.

## Alternativas consideradas

- **`Pageable` de Spring en el controller y `Page<T>` en la respuesta.** Requiere menos código,
  pero:
  - mete Spring Data en el controller y el service;
  - hace que el JSON dependa de la versión de Spring Data;
  - sin una lista de campos, permite ordenar por cualquier propiedad de la entity.
- **Órdenes completas paginadas.** Es sencillo, pero carga las líneas de cada orden solo para
  mostrar una fila.
- **Paginación por cursor (keyset).** Es mejor para tablas enormes o scroll infinito, y se puede
  agregar más adelante a un listado concreto. Para pantallas de administración con "página N de M"
  basta con offset, que además es más simple.
- **Calcular el total en SQL** (`sum(quantity * unit_price)`). Repetiría la regla del model en
  otro lugar.

## Consecuencias

- Cada listado nuevo sigue la receta de `CLAUDE.md`: un record de readmodel y otro de filtro, un
  método en el contrato, una `@Query` con proyección y `countQuery`, la lista de campos ordenables
  y un DTO de resumen.
- Cada valor calculado que haga falta ordenar o filtrar necesita su propia columna derivada. La
  fase 3 incluirá `total_amount` en la primera migración de Flyway.
- Cada página ejecuta un `count`. En tablas muy grandes, ese listado puede pasar a keyset.
