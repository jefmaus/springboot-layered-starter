# ADR 0007: Comunicación entre funcionalidades, eventos, integraciones externas y tareas programadas

- **Estado:** aceptada
- **Fecha:** 2026-12-11

## Contexto

Hasta la fase 4, la regla 1 de ArchUnit prohibía cualquier dependencia entre funcionalidades. Con
una sola funcionalidad de negocio (`orders`) no hacía falta más. En la fase 5 llegan dos
funcionalidades que la necesitan:

- **`products`**, el catálogo. Una orden ya no confía en el precio que manda el cliente: lo pide
  al catálogo, y `orders` tiene que consultar a `products` **mientras atiende la petición**.
- **`notifications`**, los avisos por email. Reacciona a lo que **ya pasó** en `orders` (una orden
  confirmada o cancelada), necesita el email del cliente (`users`) y habla con un **servicio
  externo** que puede estar lento o caído.

Además, una orden PENDING que nadie confirma tiene que caducar sola: una **tarea programada**, que
no nace de ninguna petición.

Antes de esta fase, el aviso de confirmación salía de un `TransactionTemplate` con un callback
después del commit. Si la aplicación se caía entre el commit y el envío, el aviso se perdía y nadie
se enteraba.

## Decisión

### 1. Una funcionalidad solo ve de otra su `api`

Cada funcionalidad puede publicar un paquete **`<funcionalidad>.api`** con su contrato público:

- **interfaces** de consulta (`ProductCatalog`, `UserDirectory`), que implementa un `@Service` de la
  propia funcionalidad (`ProductCatalogService`, `UserDirectoryService`), con su `@PreAuthorize`;
- **records** con los datos que cruzan la frontera (`CatalogProduct`, `UserContact`) y los
  **eventos** (`OrderConfirmed`, `OrderCancelled`);
- **enums**.

Todo en Java puro. Solo pueden aparecer tipos de `java..`, de otra `api` y de `shared.model`
(`Money`). Nunca el model, una entity o un DTO: si el model de `products` cambia, `orders` no se
entera.

Cómo elegir:

| Necesito… | Uso |
|---|---|
| Un dato de otra funcionalidad para terminar **esta** operación (el precio) | Una interfaz de su `api` (llamada síncrona, en mi transacción) |
| Avisar de algo que **ya pasó**, sin esperar a quien reaccione (enviar un email) | Un evento de mi `api` |

ArchUnit lo vigila:

- las funcionalidades no dependen entre sí, salvo a través de `..api..`;
- no hay ciclos entre funcionalidades, ni siquiera a través de la `api`;
- la `api` es Java puro y solo tiene interfaces, records y enums.

### 2. Eventos de dominio con Spring Modulith (solo la parte de eventos)

El service publica el evento **dentro de su transacción**, después de `save`:

```java
order.confirm();
orderRepository.save(order);
events.publishEvent(new OrderConfirmed(...));
```

Spring Modulith guarda cada publicación en la tabla **`event_publication`**, en esa misma
transacción. Es el patrón *outbox*:

- si la transacción se revierte, el evento no existe;
- si hace commit, se entrega **después** del commit, en otro hilo;
- si la aplicación se cae antes de entregarlo, la fila sigue ahí y se vuelve a intentar.

**Quien escucha** vive en `<funcionalidad>.listener`:

- usa `@ApplicationModuleListener`, que reúne `@TransactionalEventListener`, `@Async` y
  `@Transactional(REQUIRES_NEW)`;
- si llama a un servicio externo, usa `propagation = NOT_SUPPORTED`, para no tener una conexión de
  la base ocupada durante la llamada HTTP;
- no tiene reglas: llama a su service con `RunAs.system(...)`, porque en ese hilo no hay usuario.

**Garantía: al menos una vez.** Un evento puede entregarse dos veces (un reintento después de un
fallo a medias, o dos instancias reintentando la misma publicación). Los listeners tienen que
**tolerar duplicados**:

- un email repetido es aceptable;
- un cobro repetido no lo es, y necesita una clave de idempotencia.

**Ciclo de vida de una publicación:**

- `completion-mode: delete`: al completarse, se borra. La tabla solo contiene lo pendiente o
  fallido.
- Si el listener lanza una excepción, la publicación queda **FAILED**, y `FailedEventResubmissionJob`
  la reintenta:
  - cada `app.events.resubmission.interval` (5 min);
  - solo las que tienen más de `min-age` (1 min);
  - en lotes de `batch-size` (100);
  - hasta `max-attempts` (10) intentos. Después se queda en la tabla para revisarla a mano.
- `spring.modulith.events.staleness.*` (5 min): una publicación que lleva demasiado tiempo en
  PUBLISHED, PROCESSING o RESUBMITTED (la instancia murió a mitad de camino) se da por fallida, y
  el job la vuelve a intentar.

**El evento es un contrato.** En `event_publication` se guarda el nombre de la clase y el JSON del
evento. Si se renombra o se mueve la clase, o se quita un campo, las publicaciones pendientes ya no
se pueden leer. Por eso los eventos son records de la `api`, se nombran en pasado y solo se les
**agregan** campos. Para un cambio incompatible, se crea un evento nuevo.

**Se usan solo tres artefactos de Spring Modulith:**

- `spring-modulith-events-api`;
- `spring-modulith-events-jdbc`;
- `spring-modulith-events-jackson`.

No se usa el starter ni `ApplicationModules.verify()`, por tres razones:

- el starter trae `spring-modulith-core` y ArchUnit al classpath de producción;
- su modelo de módulos (cada paquete de primer nivel es un módulo, con `internal` como zona
  privada) se superpone con `ArchitectureTest`, que ya vigila lo mismo con nuestros nombres de
  capas;
- cambiar a ese modelo más adelante es agregar dependencias, sin reescribir nada.

La tabla la crea una migración propia (hoy `V1__shared_create_event_publication.sql`, ADR 0014),
con el esquema v2 de Modulith para PostgreSQL, y no `jdbc.schema-initialization`: el esquema solo
cambia con Flyway (ADR 0005).

### 3. Integraciones externas: un puerto y sus adaptadores

`<funcionalidad>.client` contiene una **interfaz en Java puro** que habla en términos del model
(`EmailClient.send(EmailMessage)`). Sus implementaciones viven en un subpaquete por tecnología:

- `client.http.HttpEmailClient`: una HTTP Interface (`@HttpExchange`) sobre `RestClient`;
- `client.log.LoggingEmailClient`: solo registra el asunto en el log.

La propiedad `app.notifications.email.enabled` elige una con `@ConditionalOnBooleanProperty`.

- **Producción: apagado por defecto** (solo el log). Es el mismo criterio que el ADR 0003: lo que
  sale de la empresa se enciende de forma explícita, con `APP_NOTIFICATIONS_EMAIL_ENABLED=true` y
  `APP_NOTIFICATIONS_EMAIL_BASE_URL`.
- **Desarrollo:** Mailpit en `compose.yaml`. Los emails se ven en http://localhost:8025, y nada
  sale de la máquina.

Reglas de toda integración:

- **Timeouts siempre:** `spring.http.clients.connect-timeout` (2 s) y `read-timeout` (5 s) para
  todos los clientes HTTP. Un servicio lento no puede dejar hilos colgados.
- **Reintentos solo de lo pasajero:** se usa `RetryTemplate` con `RetryPolicy` de Spring
  Framework 7, con espera exponencial y un tope. Se reintentan errores de red, 5xx y 429; un 4xx
  no, porque el proveedor ya dijo que la petición está mal.
- **Los errores HTTP no salen del client:** se traducen a una excepción de la funcionalidad que
  hereda de **`ExternalServiceException`** (nueva en `shared.exception`). Si ocurre durante una
  petición, `GlobalExceptionHandler` responde **502** con un detalle genérico. Si ocurre en un
  listener, el evento queda FAILED y se reintenta.
- **Nada personal en los logs:** `EmailMessage.toString()` no incluye el destinatario, y los
  errores mencionan solo el asunto.

ArchUnit vigila que el contrato del `client` sea Java puro, que el service no vea
`client.http`/`client.log` ni `org.springframework.web.client`, y que las excepciones HTTP no
salgan del client.

No se incluye un *circuit breaker* (Resilience4j): con timeouts, reintentos acotados y entrega
asíncrona, un proveedor caído no tumba la aplicación. Se agrega cuando una integración crítica esté
en el camino síncrono de una petición.

### 4. Tareas programadas

`<funcionalidad>.job` contiene clases que implementan `SchedulingConfigurer` y registran una
`FixedDelayTask`:

- el intervalo sale de un record `@ConfigurationProperties` validado. No se usa
  `@Scheduled("${…}")`, porque esas cadenas no se validan y se parecen demasiado a `@Value`;
- la tarea se enciende con `app.<funcionalidad>.<tarea>.enabled`: encendida en producción, apagada
  en los tests (`@IntegrationTest`), que llaman al service directamente;
- no tiene reglas: llama a un método del service con `RunAs.system(...)`. El método lleva
  `@PreAuthorize("hasRole('ADMIN')")`, como cualquier otro;
- captura y registra cualquier excepción, para que el planificador siga funcionando.

`OrderExpirationJob` cancela las órdenes PENDING más viejas que `app.orders.expiration.pending-ttl`
(48 h) y publica `OrderCancelled` con motivo `EXPIRED`. Cada orden se procesa en **su propia
transacción**: si una falla o choca con otra edición (bloqueo optimista), se salta solo esa.

**Varias instancias:** las dos tareas son seguras si corren a la vez en varias instancias:

- el bloqueo optimista evita una doble cancelación;
- un evento reenviado dos veces lo tolera el listener.

Sin embargo, hacen trabajo repetido. Cuando una tarea sea costosa, se agrega
[ShedLock](https://github.com/lukas-krecan/ShedLock) (con su tabla en una migración) para que corra
una sola instancia a la vez.

### 5. El catálogo manda en el precio

`POST /api/orders` recibe `productId` y `quantity`. El nombre y el precio salen de
`ProductCatalog.findAvailable(...)`:

- un producto inexistente o retirado → **422** `Producto no disponible`;
- un `unitPrice` en el JSON se ignora.

La línea de la orden guarda una **copia** del nombre y del precio, porque una orden es un documento
histórico: si el producto cambia de precio mañana, la orden de ayer no cambia.

## Consecuencias

- Las funcionalidades se comunican sin conocerse por dentro, y ArchUnit lo vigila.
- Un aviso no se pierde aunque la aplicación se caiga después del commit, y un proveedor caído no
  afecta al usuario: la orden se confirma igual, y el email sale cuando el proveedor vuelve.
- Aparece una tabla más (`event_publication`) que hay que vigilar: filas FAILED con
  `completion_attempts` igual a `max-attempts` significan avisos que nunca salieron. La fase 6 la
  expone en métricas.
- Los listeners deben ser idempotentes. Es un requisito nuevo para quien agregue uno.
- La entrega es asíncrona: un test de integración que comprueba un efecto de un evento espera con
  `timeout(...)` o Awaitility (ver `OrderNotificationIntegrationTest`).

## Alternativas descartadas

- **Que una funcionalidad llame al service de otra:** acopla sus modelos, permite ciclos y obliga a
  conocer sus DTOs.
- **`@TransactionalEventListener` + `@Async` sin outbox** (lo equivalente a la fase 4): el evento
  vive solo en memoria y se pierde si la aplicación se cae entre el commit y la entrega.
- **Un broker (Kafka, RabbitMQ):** hoy toda la comunicación es dentro del mismo proceso. Si una
  funcionalidad se separa en otro servicio, Spring Modulith puede *externalizar* los eventos
  (`@Externalized`) a un broker desde la misma tabla.
- **Spring Modulith completo:** ver el punto 2.
- **Spring Retry / Resilience4j para los reintentos:** Spring Framework 7 ya trae `RetryTemplate` y
  `RetryPolicy`, y no hace falta otra dependencia.
