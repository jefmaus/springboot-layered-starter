# ADR 0017: Las vistas de los listados viven en el model

- **Estado:** aceptada. Reemplaza el paquete `readmodel` del [ADR 0002](0002-paginacion-y-camino-de-solo-lectura.md)
  (punto 4). El camino de solo lectura sigue igual.
- **Fecha:** 2026-12-16

## Contexto

El ADR 0002 creó un paquete `<funcionalidad>.readmodel` para los records de los listados
(`OrderSummary` y `OrderSummaryFilter`). Esos records hacen falta: el repository no puede devolver
el agregado (cargaría las líneas de cada orden) ni el DTO (dependería de la capa web).

Lo que no hacía falta era un paquete propio. Por solo dos records por funcionalidad, el paquete
sumaba una capa más al árbol, dos reglas en `ArchitectureTest` (quién lo ve y que solo tenga
records) y un concepto más que aprender.

## Decisión

- `*Summary` y `*SummaryFilter` viven en el paquete `model` de su funcionalidad, junto al agregado.
- Siguen siendo records en Java puro, con tipos del model (`OrderId`, `Money`). Les aplican las
  reglas del model: Java puro y sin `set*`.
- El camino de solo lectura no cambia: `Repository.findSummaries → proyección JPQL (*Row) → *Summary → DTO`.
  Leer una lista no carga el agregado ni pasa por sus reglas.
- El nombre separa la vista del agregado: `Order` tiene reglas y `OrderSummary` solo transporta
  datos.

## Alternativas consideradas

- **Dejar el paquete `readmodel`.** Separa mejor a la vista, pero cuesta una capa y dos reglas
  para muy poco código.
- **Que el repository devuelva el DTO.** Una clase menos, pero ata el contrato del repository a la
  capa web y rompe el desacoplamiento del ADR 0001.
- **Construir el `*Summary` directamente desde el JPQL, sin `*Row`.** No se puede: el constructor
  de `select new` recibe tipos de columna, no `OrderId` ni `Money`.

## Consecuencias

- La receta del listado de `CLAUDE.md` y la skill `new-feature` crean los records en `model/`.
- `ArchitectureTest` pierde la capa `ReadModel` y la regla «el readmodel son records». Que una
  vista sea un record ya no lo vigila ArchUnit; lo dice la receta.
- El model ahora lo pueden ver más capas (`api`, `client`, `config`...), igual que el resto del
  model. Las vistas no tienen reglas que proteger, así que no se pierde nada.
