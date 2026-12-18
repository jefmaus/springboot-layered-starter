# ADR 0010: Login propio con usuario, contraseña y JWT firmado por la aplicación

- **Estado:** aceptada. Reemplaza la parte de Auth0 del [ADR 0006](0006-seguridad-auth0-usuarios-y-roles-propios.md)
- **Fecha:** 2026-12-11

## Contexto

El ADR 0006 dejaba la identidad en Auth0: Auth0 emitía los tokens y la aplicación solo los
validaba. En desarrollo, los tokens salían de un emisor falso (`mock-oauth2-server`) en
`compose.yaml`.

Se pidió otra cosa, siguiendo el curso de referencia
([`platzi/curso-java-spring-security`](https://github.com/platzi/curso-java-spring-security)): un
**login propio** que valide usuario y contraseña y devuelva el JWT, para probar el API desde
Postman con ese token. Y, solo para probar, los usuarios `admin`, `customer` y `consultant` creados
al arrancar.

## Decisión

### Login

`POST /api/auth/login` con `{"username", "password"}` → `{"accessToken", "tokenType": "Bearer", "expiresIn"}`.

- Las contraseñas se guardan con **BCrypt** (`PasswordEncoderFactories.createDelegatingPasswordEncoder()`:
  el hash lleva el prefijo `{bcrypt}`, así se puede cambiar de algoritmo sin invalidar los que ya
  existen). Como en el curso, `UserDetailsService` + `DaoAuthenticationProvider` + `AuthenticationManager`.
- **Contraseña incorrecta y usuario inexistente dan el mismo 401** ("Usuario o contraseña
  incorrectos"). Que el usuario está deshabilitado solo se dice con la contraseña correcta: se
  comprueba después de la contraseña (`postAuthenticationChecks`), así nadie averigua qué
  usuarios existen.
- Lo de `users` (contraseñas, login) vive en `users`. `shared.security` solo define el puerto
  `UserAccountProvider` (buscar el usuario de un token), que implementa `users`. El token lo firma
  `AuthService` con el `JwtEncoder` de `users.config.AuthConfig`, que también define el
  `PasswordEncoder` (al principio había una interfaz
  `AccessTokenIssuer`; el [ADR 0012](0012-simplificaciones.md) la quitó).

### Token

- **HS256 con una clave de la aplicación** (`app.security.jwt.secret`, en producción
  `APP_SECURITY_JWT_SECRET`, mínimo 32 caracteres; sin ella no arranca y lo dice). La misma
  aplicación firma y valida, así que no hace falta un par de claves. Si otro servicio tuviera que
  validar los tokens, se pasaría a RS256 con JWKS (ver «Alternativas»).
- Claims: `iss` (`app.security.jwt.issuer`, por defecto el nombre de la aplicación), `sub` (el
  nombre de usuario), `iat`, `exp` (`app.security.jwt.ttl`, **1 hora** por defecto, hoy 12 horas;
  de 1 minuto a 24 horas), `jti`, `uid` y `roles`. **Los roles del token son informativos:** en
  cada petición se leen de la base, así un cambio de roles o un bloqueo vale al instante.
- **Se valida con el Resource Server de Spring** (`oauth2ResourceServer().jwt()` +
  `NimbusJwtDecoder.withSecretKey`), no con un filtro propio como el `JwtFilter` del curso. Hace lo
  mismo con menos código propio: firma, `exp`/`nbf`, `iss`, `sub` y `typ`, y responde 401 con
  `WWW-Authenticate: Bearer` en lugar del 500 o 403 que daba el filtro del curso con un token malo.
- El usuario del token tiene que existir y estar habilitado en cada petición; si no, 401.

### Roles y usuarios

- Los roles (`ADMIN`, `CUSTOMER`, `CONSULTANT`) están en la tabla `roles`, que **llena la migración
  de users** (hoy V2, ADR 0014), no el cargador de prueba: la aplicación los necesita siempre,
  también en producción.
  `user_roles.role` es clave foránea a `roles.code`.
- **Ya no hay alta automática.** Un ADMIN crea los usuarios con `POST /api/users` (con su
  contraseña y sus roles).
- **Usuarios de prueba** (`users.demo.TestUsersLoader`, un `CommandLineRunner`): crea
  `admin/admin`, `customer/customer` y `consultant/consultant` si no existen. Solo con
  `app.users.test-users.enabled=true`, que está en `false` en `application.yml` y en `true` en
  `application-dev.yml`. La clase explica cómo quitarlo. `SecureDefaultsIntegrationTest` vigila
  que no se encienda en producción.
- **Primer ADMIN en producción:** no hay usuarios de prueba, así que se crea uno a mano (ver README).

### Se quita

`mock-oauth2-server` de `compose.yaml`, `APP_SECURITY_ISSUER_URI`, `APP_SECURITY_AUDIENCE`,
`app.users.default-roles` y `app.users.initial-admins`.

## Consecuencias

- Las contraseñas son ahora responsabilidad de la aplicación: hash BCrypt, nunca en un log ni en
  un `toString()`, como máximo 72 caracteres (lo que BCrypt tiene en cuenta).
- **No hay límite de intentos fallidos** en la aplicación. En producción el login va detrás de un
  balanceador o API gateway que limite las peticiones por IP a `/api/auth/login`. Si no lo hay,
  es lo primero que hay que agregar.
- No hay refresh token ni logout: el token caduca en una hora (hoy 12 horas por defecto) y se vuelve a pedir. Para cortar el
  acceso antes, el ADMIN deshabilita al usuario (vale desde la siguiente petición).
- Cambiar la clave invalida todos los tokens emitidos (todos tienen que volver a iniciar sesión).

## Alternativas descartadas

- **Seguir con Auth0:** descartado a pedido. Si más adelante se vuelve a un proveedor externo,
  solo cambian el `JwtDecoder` y el login; los permisos, los roles y el resto no.
- **RS256 con un par de claves propio:** útil si otros servicios validan los tokens. Aquí solo
  los valida la misma aplicación, y una clave HMAC es más simple de configurar.
- **El `JwtFilter` del curso:** el Resource Server de Spring ya hace eso y responde mejor a los
  errores.
- **Crear los roles en el `CommandLineRunner`:** en producción no se ejecuta, y la tabla quedaría
  vacía.
