# ADR 0015: Denegar por defecto las rutas fuera del API

- **Estado:** aceptada. La capa de operaciones la cambia el
  [ADR 0016](0016-permisos-en-cada-puerta-de-entrada.md): el permiso de cada ruta va en su controller.
- **Fecha:** 2026-12-15

## Contexto

La última regla de `SecurityConfig` era `anyRequest().authenticated()`. Cualquier ruta quedaba
abierta a cualquier usuario con token, también una que no escribimos: por ejemplo, la de un starter
que publica endpoints propios (Spring Data REST, una consola web). Esas rutas no pasan por los
services, así que ningún `@PreAuthorize` las protege. OWASP pide denegar por defecto todo lo que no
sea público.

También se evaluó llevar a `SecurityConfig` los roles de cada endpoint (reglas por URL) y dejar
`@PreAuthorize` solo para lo que se llama sin pasar por HTTP.

## Decisión

Dos capas, cada una con una sola responsabilidad:

| Capa | Dónde | Qué decide |
|---|---|---|
| Rutas | `SecurityConfig` | Qué rutas existen: `/api/**` pide token, unas pocas son públicas y el resto se niega |
| Operaciones | `@PreAuthorize` en cada service (ADR 0006) | Qué rol puede hacer cada cosa, venga de HTTP, de una tarea, de un evento o de otra funcionalidad |

- La regla final pasa a ser `requestMatchers("/api/**").authenticated()` y después
  `anyRequest().denyAll()`.
- Lo público no cambia: `POST /api/auth/login`, Actuator (health, info y prometheus, en el puerto
  8081), `/error` y Swagger (apagado en producción). Los metadatos de OAuth2
  (`/.well-known/oauth-protected-resource`, que anuncia la cabecera `WWW-Authenticate`) los
  atiende un filtro de Spring antes de estas reglas.
- Todo controller vive bajo `/api`. Abrir una ruta fuera del API (un webhook, por ejemplo) es una
  decisión explícita en `SecurityConfig`.
- Lo negado responde 403 con token y 401 sin él, en ProblemDetail. Dentro de `/api`, una ruta que
  no existe sigue respondiendo 404 a quien tiene token.

## Alternativas descartadas

- **Roles por URL en `SecurityConfig` y `@PreAuthorize` solo para lo interno.**
  - Un mismo método se llama por HTTP y desde dentro: hoy `createOrder`, `confirmOrder`,
    `updateProduct` y `createUser` también los llaman los cargadores de datos. El permiso
    dependería del camino de la llamada, y una entrada nueva (una tarea, un consumidor de mensajes)
    llamaría al método sin comprobar el rol.
  - ArchUnit no puede vigilar de forma fiable qué métodos se llaman solo por HTTP, ni que cada
    endpoint tenga su regla.
  - Cada ruta quedaría escrita dos veces (en el controller y en `SecurityConfig`), y el orden
    importaría: `/api/users/me` tendría que ir antes que `/api/users/{id}`.
  - `shared` conocería las rutas y los roles de todas las funcionalidades, y cada funcionalidad
    nueva editaría `SecurityConfig`.

  Ganaría una cosa: el 403 llegaría antes de validar el cuerpo. Hoy, un rol sin permiso que manda
  datos inválidos recibe 400. Se acepta, porque el formato del cuerpo es el contrato público del API.
- **Los roles en los dos sitios (URL y `@PreAuthorize`).** Las reglas se duplican y terminan por no
  coincidir.

## Consecuencias

- Lo que se olvida en cualquiera de las dos capas queda cerrado: una ruta que nadie abrió se niega,
  y un método de service sin `@PreAuthorize` no pasa el build.
- Una funcionalidad nueva bajo `/api` no toca `SecurityConfig`.
- Un controller fuera de `/api` responde 403 hasta que se abra su ruta en `SecurityConfig`.
