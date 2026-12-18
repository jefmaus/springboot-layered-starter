# ADR 0011: Capa `demo` para los datos de ejemplo y registro de propiedades por escaneo

- **Estado:** aceptada. La excepción del punto 1 (`@EnableConfigurationProperties` en las
  `@Configuration`) la reemplaza el [ADR 0013](0013-codigo-simple-y-los-tests-se-adaptan.md).
- **Fecha:** 2026-12-14

## Contexto

En cada funcionalidad, el paquete `config` tenía tres tipos de clases distintos:

- **Las propiedades** (`OrderProperties`, `app.orders.*`). Son configuración de verdad.
- **Una clase vacía que solo registraba esas propiedades**, como esta:

  ```java
  @Configuration
  @EnableConfigurationProperties(OrderProperties.class)
  public class OrderConfig {}
  ```

  Era una clase por funcionalidad que no hacía nada más (`OrderConfig`, `NotificationConfig`,
  `EventConfig`).
- **Los cargadores de datos de ejemplo** (`OrderDemoDataLoader`, `ProductDemoDataLoader` y
  `TestUsersLoader`). Son `CommandLineRunner`: crean datos al arrancar, solo en `dev`. No son
  configuración. Estaban en `config` porque la regla 3 de ArchUnit pide que toda clase viva en una
  capa conocida, y ninguna otra encajaba.

En un proyecto organizado solo por capas, nada de esto viviría en `config`. Mezclar los cargadores
con la configuración hace más difícil ver qué hay que borrar antes de producción y qué no.

## Decisión

### 1. Las propiedades se registran con `@ConfigurationPropertiesScan`

- `Application` lleva `@ConfigurationPropertiesScan`. Spring registra solo todos los records
  `@ConfigurationProperties` del proyecto.
- Se borran las clases que solo registraban propiedades: `OrderConfig`, `NotificationConfig` y
  `EventConfig`.
- **Excepción:** una `@Configuration` que usa sus propiedades las sigue registrando con
  `@EnableConfigurationProperties`. Es el caso de `SecurityConfig`, `PaginationWebConfig` y
  `OpenApiConfig`.

  El motivo es que los tests de slice, como `@WebMvcTest`, no aplican el escaneo de la clase
  principal. Si se quita esa anotación, `OrderControllerTest` no arranca porque falta
  `PaginationProperties`. Se comprobó al hacer este cambio.

Resultado: una funcionalidad nueva solo crea su record `*Properties` en `config`, sin clase que lo
active.

### 2. Una capa nueva: `demo`

- Los cargadores pasan de `<funcionalidad>.config` a `<funcionalidad>.demo`:
  - `orders.demo.OrderDemoDataLoader`;
  - `products.demo.ProductDemoDataLoader`;
  - `users.demo.TestUsersLoader`.
- `config` queda solo para la configuración.
- `demo` es todo lo que se borra antes de producción. Lo que no esté ahí no hay que tocarlo.

### 3. Reglas de ArchUnit

- `..demo..` es una capa conocida (regla 3).
- Nadie puede usar `demo` (como `listener` y `job`: la invoca Spring). `demo` puede usar el
  service, los DTOs, la `api` de otras funcionalidades, `shared.security`, `shared.model` y
  `shared.pagination`, que es lo que necesita un cargador para pasar por el service con `RunAs`.
- **Regla nueva (17):** toda clase que implementa `CommandLineRunner` o `ApplicationRunner` vive en
  `demo`. Se comprobó que falla con un `CommandLineRunner` puesto en `orders.config`.

## Consecuencias

- `config` vuelve a significar lo que dice: propiedades y configuración.
- Hay una carpeta más por funcionalidad, pero solo en las que tienen datos de ejemplo.
- Conviven dos formas de registrar propiedades: el escaneo para la mayoría y
  `@EnableConfigurationProperties` en las `@Configuration` que las usan. `CLAUDE.md` explica cuándo
  se usa cada una.
- Un `CommandLineRunner` que no sea de datos de ejemplo (por ejemplo, una migración de datos al
  arrancar) no tiene sitio. Si hace falta, se decide en un ADR nuevo.
