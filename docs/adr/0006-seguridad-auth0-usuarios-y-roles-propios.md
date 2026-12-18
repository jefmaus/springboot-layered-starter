# ADR 0006: Seguridad con Auth0 como emisor, y usuarios y roles propios

- **Estado:** reemplazada en parte por el [ADR 0010](0010-login-propio-con-jwt.md): ya no hay Auth0 ni alta
  automática. Los permisos, los roles, el 404 para lo ajeno y la auditoría siguen vigentes. La
  regla final de la configuración HTTP (punto 4) la cambia el [ADR 0015](0015-denegar-por-defecto-las-rutas-fuera-del-api.md), y
  el [ADR 0016](0016-permisos-en-cada-puerta-de-entrada.md) lleva el permiso de cada ruta al controller.
- **Fecha:** 2026-12-10

## Contexto

Hasta la fase 3, el API estaba abierto. Un backend de empresa necesita:

- saber **quién** hace cada petición;
- decidir **qué** puede hacer, según su rol y según de quién es cada recurso;
- dejar rastro de **quién cambió qué**.

Se tomó como referencia el curso de Platzi
[`platzi/curso-java-spring-security`](https://github.com/platzi/curso-java-spring-security), rama
`main`. Su estructura es clara y se conserva lo bueno:

- una sola `SecurityFilterChain`, sin sesión;
- `@EnableMethodSecurity` con `@PreAuthorize`;
- usuarios y roles en tablas propias;
- auditoría con `@CreatedBy` y `AuditorAware`.

Pero se corrigen estos problemas:

| # | En el curso | Aquí |
|---|---|---|
| 1 | La clave del JWT (HMAC256) está escrita en el código, y es corta | No hay secreto: Auth0 firma con RS256 y la aplicación descarga sus claves **públicas** (JWKS) |
| 2 | Al validar el token no exige el `iss` ni revisa la audiencia | Se valida la firma, `exp`/`nbf`, **`iss`**, **`aud`**, `typ` y que `sub` no esté vacío. Sin `aud`, entraría un token emitido para otra API del mismo tenant |
| 3 | Un usuario bloqueado sigue entrando: solo se comprueba en el login, y los tokens duran 15 días | `enabled` se comprueba **en cada petición** (un usuario deshabilitado recibe 401 en la siguiente), y Auth0 emite tokens de ≤ 1 h |
| 4 | El filtro JWT propio es frágil: una cabecera `Bearer` sola da 500, verifica el token dos veces, y un token inválido acaba en 403 | El filtro estándar de Spring (OAuth2 Resource Server): un token inválido es 401 |
| 5 | Escribe en la consola el usuario con el hash de su contraseña, y deja la seguridad en `debug` | La aplicación no tiene contraseñas. El registro `security.audit` nunca escribe tokens ni emails, y el `debug` de seguridad está comentado, solo en `dev` |
| 6 | El `AuditorAware` devuelve `null`, el usuario anónimo cuenta como autenticado, y un listener de auditoría guarda estado compartido entre peticiones | `Optional.empty()` sin usuario o con el anónimo, columnas de auditoría `NOT NULL`, y solo `AuditingEntityListener` de Spring Data, sin estado |
| 7 | `username varchar(20)` como clave primaria, y los roles son texto libre | `id uuid` como clave, el `subject` de Auth0 con un índice único, y los roles son un enum. ArchUnit comprueba que los nombres de `hasRole('…')` existen |
| 8 | Las reglas de acceso, repartidas en 3 sitios: el orden de `requestMatchers`, un `@Secured` en el service y un `if` que inventa una authority | Solo en el service, con `@PreAuthorize` en cada método público. Lo vigila ArchUnit |
| 9 | Los 401 y 403 no usan el formato de error del API | ProblemDetail desde `GlobalExceptionHandler`. Sin esto, su catch-all convertiría en 500 el rechazo de `@PreAuthorize` |
| 10 | No tiene tests de seguridad, solo `contextLoads` | Tokens firmados de verdad en los tests, con las mismas reglas de validación que producción |
| 11 | `.csrf().disable()` y `.and()`, que ya no existen en Spring Security 7; CORS con `localhost:4200` fijo en el código | El DSL de lambdas de Spring Security 7.1; los orígenes CORS en la configuración |
| 12 | Un login propio, que devuelve el token en una cabecera de la respuesta y no limita los intentos | No hay login: el login, el MFA y la protección contra fuerza bruta son cosa de Auth0 |

## Decisión

1. **Auth0 emite los tokens; la aplicación solo los valida (OAuth2 Resource Server).**
   - **La identidad** (contraseña, MFA, login social) la gestiona Auth0, y la aplicación nunca ve
     una contraseña. **Los permisos** son nuestros.
   - El `JwtDecoder` es perezoso: no llama a Auth0 al arrancar, sino con el primer token.
   - Los validadores salen de `SecurityConfig.tokenValidator(issuer, audience)`, que también usan
     los tests.
   - Configuración: `app.security.issuer-uri` y `app.security.audience`. En producción llegan por
     `APP_SECURITY_ISSUER_URI` y `APP_SECURITY_AUDIENCE`; si faltan, la aplicación no arranca y
     dice cuál falta.
   - **CSRF desactivado:** el token viaja en la cabecera `Authorization`, no en una cookie, así que
     otra web no puede hacer que el navegador lo envíe solo.
   - **CORS cerrado por defecto.** Se abre por orígenes exactos (`app.security.cors.allowed-origins`),
     nunca con `*`.
2. **Usuarios y roles en nuestra base: la funcionalidad `users`.**
   - Roles: `ADMIN`, `CUSTOMER` y `CONSULTANT` (`shared.model.Role`), **varios por usuario**
     (tabla `user_roles`).
   - **Alta automática:** el primer token válido de alguien crea su usuario con
     `app.users.default-roles` (por defecto `CUSTOMER`; puede quedar vacío). Los `sub` de
     `app.users.initial-admins` reciben además `ADMIN`: así se crea el primer administrador en
     producción.
   - Si dos primeras peticiones llegan a la vez, la segunda choca con el `subject` único y lee el
     usuario que creó la primera.
   - El model protege a la aplicación de quedarse sin administradores: nadie se quita a sí mismo
     `ADMIN` ni se deshabilita a sí mismo.
   - La configuración vive en `app.users.*` (no en `app.security.*`, como decía el plan), porque es
     de la funcionalidad `users`.
   - La migración se llama `V2__users_create_tables.sql` y no `V2__security_…`, como anticipaba el
     ADR 0005, porque sigue la convención `V<n>__<funcionalidad>_<qué>.sql`.
3. **`shared` no conoce `users`: un puerto.**
   - `shared.security.UserAccountProvider` es una interfaz que la seguridad usa para traducir el
     `sub` del token en un usuario con roles. La implementa `users.service.UserAccountService`.
   - Los services piden el usuario a `CurrentUser`, no a `SecurityContextHolder`: así se prueban
     con un mock y sin Spring Security.
   - `RunAs.system(...)` y `RunAs.user(...)` ejecutan código en nombre de alguien. Lo usan los
     cargadores de datos de ejemplo y, en la fase 5, las tareas internas.
4. **Los permisos viven en el service, y se deniega por defecto.**
   - Cada método público de un `@Service` lleva `@PreAuthorize`. Si falta, falla el build
     (ArchUnit). `isAuthenticated()` cuando basta con un token válido; `permitAll()` solo para
     `UserAccountService.resolve`, que se ejecuta durante la autenticación.
   - Las reglas **por rol** van en `@PreAuthorize`. Las reglas **por recurso** (cada CUSTOMER solo
     con sus órdenes) van en el cuerpo del service, con ayuda del model (`Order.isOwnedBy`).
   - **Lo ajeno responde 404, no 403**: un CUSTOMER que pide la orden de otro recibe "no
     encontrada", para no revelar que existe. Pedir explícitamente lo ajeno (`?customerId=otro`)
     sí es 403.
   - A un CUSTOMER se le **fuerza** el filtro `customerId` a su id en los listados.
   - La configuración HTTP solo exige un token (`anyRequest().authenticated()`), salvo `/error` y la
     documentación (que en producción está apagada).
   - Se usa solo `@PreAuthorize`: `@Secured` y `@RolesAllowed` están prohibidos, y los nombres de
     rol de `hasRole('…')` deben existir en `Role` (ArchUnit). Un rol mal escrito no da error:
     deja a todos sin acceso sin avisar.
5. **Errores en el mismo formato que el resto del API.**
   - **401** (sin token, token inválido o usuario deshabilitado), con la cabecera
     `WWW-Authenticate: Bearer`.
   - **403** (el rol no alcanza, o `ForbiddenException` cuando el recurso no es suyo).
   - Los dos salen en ProblemDetail desde `GlobalExceptionHandler`: el entry point y el access
     denied handler de Spring Security le pasan la excepción. Sin esto, el catch-all convertiría el
     rechazo de `@PreAuthorize` en un 500.
6. **Auditoría.**
   - Columnas `created_by`, `updated_by` y `updated_at` (`shared.entity.AuditedEntity`), que llena
     Spring Data con el id del usuario o `system`.
   - `created_by` es `updatable = false`: el mapper crea una entity nueva en cada `save`, y el
     `merge` lo pisaría.
   - Eventos de seguridad en el logger `security.audit`, una línea `event=… actor=… clave=valor`
     por evento: `USER_REGISTERED`, `ROLES_CHANGED`, `USER_DISABLED`, `USER_ENABLED`,
     `ACCESS_DENIED` y `AUTHENTICATION_FAILED`. Los cambios se registran después del commit. En la
     fase 6 saldrán en JSON.
7. **Desarrollo y tests sin Auth0.**
   - En `compose.yaml`, [mock-oauth2-server](https://github.com/navikt/mock-oauth2-server) hace de
     Auth0: firma tokens RS256 de verdad y publica su JWKS. Cada `client_id` se convierte en
     `sub=dev|<client_id>`. Ver `requests.http`.
   - Los tests firman sus tokens con un par de claves que se genera en cada ejecución
     (`support/TestJwt`) y los validan con `SecurityConfig.tokenValidator`.

## Configurar Auth0 en producción

1. En Auth0, **Applications → APIs → Create API**:
   - **Identifier:** la audiencia, por ejemplo `https://api.mi-empresa.com`. Es el valor de
     `APP_SECURITY_AUDIENCE`.
   - **Signing algorithm:** RS256.
   - **Token Expiration:** 3600 s o menos.
2. `APP_SECURITY_ISSUER_URI=https://<tu-tenant>.auth0.com/` (o el dominio propio), **con la barra
   final**: Auth0 la pone en el `iss` de sus tokens, y la comparación es exacta.
3. `APP_USERS_INITIAL_ADMINS=auth0|…`: el `sub` de la primera persona administradora (se ve en
   Auth0, en **User Management → Users**). Una vez creada, puede dar roles desde el API.
4. Opcional: el email. Los access tokens de Auth0 no lo traen. Para guardarlo, se agrega una
   **Action** de login que lo ponga en un claim con espacio de nombres, por ejemplo
   `https://mi-empresa.com/email`, y se configura `APP_SECURITY_EMAIL_CLAIM` con ese nombre.
5. El frontend pide los tokens a Auth0 con esa audiencia, y la aplicación configura su origen en
   `APP_SECURITY_CORS_ALLOWED_ORIGINS`.

## Alternativas consideradas

- **Usuarios y contraseñas propios con JWT firmado por la aplicación** (como el curso). Obliga a
  guardar contraseñas, rotar claves y construir el login, la recuperación y el MFA. Auth0 ya lo
  resuelve.
- **Roles en el token (permisos de Auth0 o un claim personalizado).** Evitan una consulta por
  petición, pero un cambio de rol o un bloqueo no se aplica hasta que caduca el token, y los
  permisos quedan en dos sitios. Se prefirió la base de datos: la consulta es por un índice único.
- **Reglas por URL en `SecurityConfig`** (`requestMatchers("/api/orders/**").hasRole(...)`). Se
  separan del caso de uso, se desordenan al crecer y no protegen al service cuando lo llama otra
  cosa que un controller (tareas, eventos).
- **Spring Authorization Server o Keycloak propios.** Dan control total, pero hay que operarlos.
  Si algún día hace falta, la aplicación no cambia: solo el `issuer-uri`.
- **403 para lo ajeno.** Es más honesto, pero revela qué ids existen.

## Consecuencias

- Toda petición al API necesita un token. En desarrollo: `docker compose up -d` también levanta el
  emisor de tokens, y `requests.http` empieza pidiéndolos.
- Cada petición autenticada hace una consulta por `subject`. Si llegara a pesar, se puede agregar
  una caché corta, a costa de que un bloqueo tarde unos segundos en aplicarse.
- Cada funcionalidad nueva declara los permisos de cada método de su service. ArchUnit no deja
  olvidarlo.
- `CreateOrderRequest` ya no trae `customerId`: el cliente es el usuario del token. Es un cambio
  del API respecto a la fase 3.
- Spring Security 7 publica, sin token, `/.well-known/oauth-protected-resource` (RFC 9728) y lo
  anuncia en `WWW-Authenticate`. Es información pública: la URL del recurso y que el token va en la
  cabecera. Detrás de un proxy, esa URL necesita las cabeceras `X-Forwarded-*` (fase 6).
