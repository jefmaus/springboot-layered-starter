# ADR 0013: El código no se adapta a los tests

- **Estado:** aceptada
- **Fecha:** 2026-12-15

## Contexto

La plantilla es la referencia con la que una IA arranca cada backend nuevo: lo que tenga de más se
copia en todos. Al revisarla aparecieron piezas que existían solo para que un test fuera más fácil,
y algunas configuraciones y comentarios que complicaban la lectura:

- `SecurityConfig` y `PaginationWebConfig` repetían `@EnableConfigurationProperties`, aunque
  `@ConfigurationPropertiesScan` ya registra las propiedades, solo porque `@WebMvcTest` no aplica el
  escaneo (ADR 0011).
- Las excepciones tenían getters (`orderId()`, `errors()`...) que solo leían los tests.
- `SecurityConfig` declaraba a mano cosas que Spring ya hace solo.
- `UserService` abría las transacciones a mano (`TransactionTemplate`) para registrar los eventos de
  seguridad después del commit.
- Quedaban restos de la etapa de Auth0: el cliente de una orden se guardaba como texto, y un usuario
  podía no tener contraseña.
- Los Javadoc tenían `{@code}`, `{@link}`, HTML y `@param`, que en el código se leen mal.

## Decisión

### 1. Nada existe en `src/main` solo para un test

El test usa lo público o prepara lo que necesita.

- Las propiedades las registra solo `@ConfigurationPropertiesScan`, también las que usa una
  `@Configuration`. Se quita `@EnableConfigurationProperties` de `SecurityConfig` y de
  `PaginationWebConfig`. Reemplaza la excepción del punto 1 del ADR 0011.
- Los tests de controller usan una meta-anotación nueva, `support.ControllerTest`: `@WebMvcTest`,
  `SecurityConfig`, `TestJwt`, las propiedades que necesitan y un `UserAccountProvider` simulado.
  Cada test ya no repite ese `@MockitoBean`.
- Fuera los getters de las excepciones que solo usaban los tests (`orderId()`, `productId()`,
  `userId()`, `sku()`, `currentStatus()`, `targetStatus()` y `errors()`), y `resource()` e `id()`
  de `ConcurrentUpdateException`, que no usaba nadie. Los tests leen `properties()`, que es lo que
  llega al JSON.
- `HttpEmailClient.isTransient` es privado: los tests de reintentos ya prueban qué se reintenta.
- `MethodSecurityConfig` sigue aparte de `SecurityConfig`, pero por responsabilidad y no por los
  tests: una decide si la petición entra (el token) y la otra activa los permisos de cada
  operación. Actualiza el motivo del punto 4 del ADR 0012.

### 2. `SecurityConfig` sin piezas redundantes

- Sin `@EnableWebSecurity`: Spring Boot la aplica solo.
- El `JwtDecoder` se usa por ser un bean; no hace falta pasarlo a mano.
- El 401 y el 403 se declaran una vez, en el resource server. El bloque `exceptionHandling`
  repetía lo mismo.
- El validador del token va dentro de `jwtDecoder`; ya no es un método público que nadie más usaba.

El comportamiento no cambia: lo comprueban los tests de controller y de seguridad (401 y 403 con
ProblemDetail).

### 3. `UserService` con `@Transactional`, como los demás

`SecurityEvents` escribe las líneas de los cambios (altas, roles, bloqueos) después del commit si
hay una transacción abierta; si se revierte, no las escribe. Así `UserService` usa `@Transactional`
como el resto de services, sin `TransactionTemplate` ni el record `RolesChange`.

### 4. Los ids de otra funcionalidad son `UUID`

Con el login propio (ADR 0010), el cliente de una orden es el id del usuario, un UUID, pero se
guardaba como texto, y `NotificationService` lo convertía con un try/catch.

- `customerId` (orders) y `productId` (order_items) pasan a `UUID` en el model, el readmodel, la
  entity y los eventos `OrderConfirmed` y `OrderCancelled`. Las columnas son uuid (ADR 0014).
- El JSON no cambia: un UUID se escribe como texto. Los eventos ya guardados en
  `event_publication` se siguen leyendo.
- `GET /api/orders?customerId=abc` (no es un UUID) responde 400, como un id inválido en la ruta.
  Antes respondía 403 a un CUSTOMER y una lista vacía al resto.
- Siguen sin clave foránea: cada funcionalidad es dueña de sus tablas.

### 5. La contraseña es obligatoria

La columna `password_hash` era opcional solo por los usuarios que venían de Auth0. Ahora es
obligatoria (ADR 0014); `User` exige el hash, y desaparecen `User.canLogIn()` y el filtro de
`UserAccountService` para usuarios sin contraseña.

### 6. Javadoc en texto plano

Los comentarios se escriben para leerlos en el código:

- sin `{@code}`, `{@link}` ni etiquetas HTML;
- sin `@param`, `@return` ni `@throws`: se explican con palabras ("Lanza X si...");
- ninguna línea empieza por `@`, porque el Javadoc la toma como una etiqueta;
- las tablas y las listas, alineadas con espacios.

Las comparaciones con el curso de referencia salen del código: ya están en la tabla del ADR 0006. El
código explica el porqué sin compararse con otro proyecto.

## Consecuencias

- `src/main` no tiene nada que exista solo para los tests. Una regla nueva en `CLAUDE.md` lo pide
  para lo que se agregue.
- `?customerId=` con un valor que no es un UUID responde 400.
