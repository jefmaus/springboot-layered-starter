# ADR 0016: El permiso de cada ruta, en su controller

- **Estado:** aceptada. Reemplaza dónde van los permisos por rol del [ADR 0006](0006-seguridad-auth0-usuarios-y-roles-propios.md)
  (punto 4) y del [ADR 0015](0015-denegar-por-defecto-las-rutas-fuera-del-api.md).
- **Fecha:** 2026-12-16

## Contexto

Hasta ahora todo método público de un service llevaba `@PreAuthorize`. Protegía cada operación
viniera de donde viniera, pero el permiso de un endpoint quedaba lejos de su ruta, y los services
mezclaban la lógica de negocio con quién puede llamarla. Para saber quién puede llamar a
`POST /api/orders/{id}/confirm` había que abrir el controller y después el service.

## Decisión

**Cada puerta de entrada declara quién puede pasar**, con `@PreAuthorize`:

| Puerta | Dónde va el permiso |
|---|---|
| HTTP (un endpoint) | En el método del controller, junto a su ruta |
| Una tarea programada (`job`) o un listener de eventos | En el método del service al que llama |
| Otra funcionalidad (por su `api`) o Spring Security (un puerto de `shared.security`) | En los métodos públicos de la clase que la implementa |

- Un método de service que solo se llama por HTTP no lleva `@PreAuthorize`: lo protege su
  controller.
- Si a un método lo llaman el API y una tarea, lleva el permiso en los dos sitios. Por HTTP hay
  que pasar los dos, así que si alguien cambia el rol en uno solo, la ruta queda más cerrada, nunca
  más abierta.
- Los datos de ejemplo (`demo`) no cuentan como puerta: solo corren en desarrollo y se borran
  antes de producción. Siguen usando `RunAs`, que también necesitan `CurrentUser` y la auditoría.
- Las reglas que dependen del recurso ("un CUSTOMER solo ve sus órdenes", lo ajeno → 404) no
  cambian: siguen en el cuerpo del service, que es quien tiene el recurso cargado.
- `SecurityConfig` tampoco cambia: decide qué rutas existen (ADR 0015), no quién las usa.

ArchUnit lo vigila:

- todo método público de un `@RestController` lleva `@PreAuthorize`;
- un método de service lleva `@PreAuthorize` si y solo si se llama sin pasar por HTTP (lo llama
  una clase de `job` o de `listener`, o su clase implementa una `api` o un puerto de
  `shared.security`);
- `@PreAuthorize` solo va en métodos, solo en controller y service, y nombra roles de `Role`.

## Alternativas descartadas

- **`@PreAuthorize` en todo método público del service (lo anterior).** Es lo más robusto y su
  regla de ArchUnit es la más simple, pero el permiso queda lejos de la ruta y el service mezcla
  quién puede llamarlo con lo que hace.
- **Solo en el controller.** Las tareas y los listeners llamarían al service sin comprobar roles.
- **Roles por URL en `SecurityConfig`.** Cada ruta se escribiría dos veces, el orden de las reglas
  importaría y, si la ruta del controller cambia y la regla no, la petición cae en
  `/api/** authenticated` y entra cualquier usuario con token. `shared` además conocería todas las
  funcionalidades (ver ADR 0015).

## Consecuencias

- Leyendo un controller se sabe quién puede llamar a cada ruta.
- Los tests de controller (`@ControllerTest`) aplican los `@PreAuthorize` y prueban el 403 de cada
  rol sin levantar la aplicación. Usan `TestJwt.withRoles(...)`.
- Si una tarea nueva llama a un método que no tenía permiso, el build falla hasta ponérselo.
- Una puerta de un tipo nuevo (un consumidor de mensajes, por ejemplo) va en `listener` o `job`
  para quedar cubierta por la regla; si no encaja, se amplía la regla con un ADR.
