# ADR 0001: arquitectura en capas organizada por funcionalidad

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto

La plantilla parte de `layered-architecture-tutorial`, que organizaba el código **por capa**: un
paquete `controller`, otro `service`, otro `repository`... Eso funciona con 1 a 3 agregados, pero
en un proyecto mediano (de 10 a 20 agregados y varios desarrolladores, personas o IA):

- cada paquete acumula decenas de clases que no tienen relación entre sí;
- un cambio en una funcionalidad obliga a abrir 6 o 7 paquetes distintos;
- nada impide que una funcionalidad use las clases internas de otra, y el acoplamiento crece sin
  que nadie lo note.

## Decisión

1. **Primer nivel por funcionalidad** (`com.example.app.<funcionalidad>`) y, **dentro de cada
   una, las mismas capas** de siempre: `controller`, `dto`, `service`, `model`, `exception`,
   `mapper`, `repository` (+ `jpa`), `entity` y `config`.
2. **`shared`** reúne lo común (value objects, excepciones base, el handler HTTP y la
   configuración transversal) y **no depende de ninguna funcionalidad**.
3. **Las funcionalidades no dependen entre sí.** Cuando haga falta comunicarlas, se decidirá en
   un ADR propio (fase 5: eventos de dominio o una API pública del service).
   *Actualización:* el [ADR 0007](0007-comunicacion-entre-funcionalidades-eventos-e-integraciones.md)
   permite que una funcionalidad vea de otra solo su paquete `api`, y agrega las capas `api`,
   `listener`, `job` y `client`.
4. **Excepciones con semántica HTTP sin HTTP:** `shared.exception` define `ApplicationException` y
   sus tres bases `NotFoundException` (404), `ConflictException` (409) y `BusinessException`
   (422). Cada excepción se describe a sí misma (`title`, `detail`, `properties`) y
   `shared.web.GlobalExceptionHandler` responde sin conocer las funcionalidades.
5. **Todo lo vigila ArchUnit** (`ArchitectureTest`). Las reglas de capas usan patrones
   (`..service..`), así que valen para cualquier funcionalidad nueva sin modificarlas.

Se mantiene lo que ya funcionaba en el tutorial: un model rico en Java puro, el contrato del
repository en Java puro con la implementación JPA aparte, DTOs como records y errores con
ProblemDetail.

## Alternativas consideradas

- **Seguir organizando por capa.** Es más simple al principio, pero no escala (ver Contexto).
- **Arquitectura hexagonal completa** (puertos de entrada y salida, adaptadores, casos de uso por
  clase). Aísla más, pero agrega mucha ceremonia para un CRUD con reglas. La inversión de
  dependencias donde más importa (la persistencia) ya la tenemos con la interfaz del repository.
- **Spring Modulith desde el principio.** Verifica módulos y trae un registro de eventos, pero se
  pospone a la fase 5, cuando exista comunicación entre funcionalidades. Por ahora ArchUnit
  cubre las reglas. En la fase 5 se adoptó solo su registro de eventos (ADR 0007).

## Consecuencias

- Agregar una funcionalidad es copiar la estructura de `orders` (receta en `CLAUDE.md`), sin
  tocar `ArchitectureTest` ni `GlobalExceptionHandler`.
- Borrar una funcionalidad es borrar su paquete.
- Hay un costo: tres representaciones por agregado (DTO, model y entity) y dos mappers. Para
  catálogos sin reglas se podrá definir una variante más ligera en un ADR futuro.
