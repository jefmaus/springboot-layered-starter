# ADR 0012: Simplificaciones, 8 clases menos sin cambiar el comportamiento

- **Estado:** aceptada. El motivo de `MethodSecurityConfig` (punto 4) lo actualiza el
  [ADR 0013](0013-codigo-simple-y-los-tests-se-adaptan.md).
- **Fecha:** 2026-12-14

## Contexto

Se revisaron todas las clases de `src/main` (unas 137) buscando ceremonia, es decir, clases que no
aportan nada:

- interfaces con una sola implementación que nadie más usa;
- clases vacías;
- copias casi iguales en cada funcionalidad.

La plantilla es la base de cada proyecto nuevo, así que cada clase de más se copia en todos.

## Decisión

### 1. Una sola excepción para el choque de versiones

`ConcurrentOrderModificationException`, `ConcurrentProductModificationException` y
`ConcurrentUserModificationException` eran la misma clase con otro sustantivo. Ahora hay una sola,
`shared.exception.ConcurrentUpdateException(resource, id, cause)` (409).

- La lanza el repository JPA de cada funcionalidad.
- El `title` del 409 pasa a ser genérico: «El recurso cambió mientras se procesaba».
- El JSON lleva `resource` e `id`.
- No se llama `ConcurrentModificationException` para no confundirla con la de `java.util`.
- Las excepciones de **negocio** siguen siendo de cada funcionalidad
  (`InvalidOrderStateException`, `DuplicateSkuException`...).

### 2. El token lo firma `AuthService`

Había tres clases (`AccessTokenIssuer`, `JwtAccessTokenIssuer` y `AccessToken`) para unas 15
líneas que solo usa el login. Ahora `AuthService` recibe el `JwtEncoder` de `SecurityConfig` (hoy en `users.config.AuthConfig`) y arma
los claims. El token y el JSON de respuesta no cambian.

### 3. `CurrentUser` es una clase

La interfaz tenía una sola implementación (`SecurityContextCurrentUser`) y solo existía para
simularla en los tests. Mockito simula clases igual. Sigue siendo la única clase que lee
`SecurityContextHolder`.

### 4. Fuera las configuraciones de una línea

- **`PasswordConfig`:** su bean pasa a `SecurityConfig` (hoy en `users.config.AuthConfig`).
- **`SchedulingConfig`:** su `@EnableScheduling` pasa a `Application`.

`MethodSecurityConfig` se queda aparte a propósito: los tests de controller cargan la seguridad
HTTP sin la de métodos.

### 5. Textos fijos de OpenAPI

`ApiDocsProperties` eran tres textos que nadie cambia por entorno. Ahora:

- el título y la descripción son constantes en `OpenApiConfig`;
- la versión sale de `build-info.properties`, o vale `dev` si no existe.

### Criterio para el futuro

Una interfaz se crea solo si es un contrato entre capas o funcionalidades: `repository`,
`client`, `api` o los puertos de `shared.security`. La clase que reemplaza a una interfaz lo
explica en su Javadoc (`CurrentUser`, `AuthService`).

## Lo que se revisó y se queda

| Pieza | Por qué se queda |
|---|---|
| Paginación propia | ADR 0002: el service y el repository no dependen de Spring Data. |
| Row → readmodel → response | La consulta JPQL devuelve tipos de columna; el readmodel, tipos del model. |
| `UserAccountProvider` | Es un puerto: `shared` no puede conocer `users`. |
| `ProductCatalogService` y `UserDirectoryService` | Separan el contrato público (`api`) de los casos de uso internos. Si el service implementara la `api`, un cambio interno podría romper a quien la consume. |
| `EmailClient` con `http` y `log` | Es la integración de referencia; `log` es el valor seguro en producción. |
| `UserAuthentication` | Con `UsernamePasswordAuthenticationToken`, `getName()` tendría que devolver el id y no el usuario: confunde más de lo que ahorra. |

## Consecuencias

- 8 clases menos en `src/main`.
- La API HTTP no cambia, salvo el `title` y el `detail` del 409 por edición simultánea, que ahora
  son genéricos.
- `AuthService` depende de `JwtEncoder`, que es Spring Security; ya dependía de su
  `AuthenticationManager`.
