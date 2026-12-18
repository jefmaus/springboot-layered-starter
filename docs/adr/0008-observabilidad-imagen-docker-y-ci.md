# ADR 0008: Observabilidad, imagen Docker e integración continua

- **Estado:** aceptada
- **Fecha:** 2026-12-11

## Contexto

Hasta la fase 5, la aplicación funcionaba, pero no estaba lista para operar en producción:

- un orquestador (Kubernetes, ECS, Nomad...) no podía saber si estaba viva ni si podía recibir
  tráfico;
- no había métricas;
- los logs iban a un archivo con un formato de texto libre, que nadie recoge dentro de un
  contenedor;
- no había imagen Docker;
- el build solo corría en la máquina de quien programaba.

## Decisión

### 1. Actuator en un puerto de gestión aparte

- `management.server.port: 8081`. El API sigue en el 8080, donde `/actuator` no existe y exige
  token como cualquier otra ruta.
- **Se exponen solo `health`, `info` y `prometheus`.** `env`, `heapdump`, `loggers` y los demás
  quedan apagados: filtran configuración, memoria o permiten cambiar la aplicación en caliente.
- **Sin token en el 8081** (`permitAll` con `EndpointRequest` en la única `SecurityFilterChain`), porque quien
  lo consulta (las sondas del orquestador y Prometheus) no tiene uno. La protección es de red:
  **el 8081 nunca se publica fuera** del clúster o del host. `SecureDefaultsIntegrationTest` vigila
  que los dos puertos sean distintos: si fueran el mismo, `/actuator/prometheus` quedaría público
  en Internet.
- **`health` sin detalles** (`show-details: never`): no dice qué base de datos hay ni su versión.
  En `dev` sí los muestra.
- Las sondas:

  | Ruta | Pregunta | Qué mira |
  |---|---|---|
  | `/actuator/health/liveness` | ¿Hay que reiniciarla? | Solo el estado interno. **No mira la base**: si PostgreSQL se cae, reiniciar la aplicación no lo arregla y solo agrava el problema |
  | `/actuator/health/readiness` | ¿Puede recibir tráfico? | El estado interno y la base (`db`) |

- `info` muestra el artefacto y su versión (`build-info`, sin la hora, porque el build es
  reproducible) y la versión de Java.

### 2. Métricas para Prometheus

Se usa `micrometer-registry-prometheus`. Spring Boot ya mide las peticiones HTTP
(`http_server_requests_seconds`), la JVM, el pool de conexiones (`hikaricp_*`), los clientes HTTP
salientes (`http_client_requests_seconds`). Todas las métricas llevan la etiqueta `application`.

Se agrega una métrica propia, `app_events_publications{status="failed|pending"}`
(`EventPublicationMetrics`), con los eventos que esperan en `event_publication` (ADR 0007). La
alerta mínima: `app_events_publications{status="failed"} > 0` durante 15 minutos, que significa
avisos que no salen.

Las métricas propias se llaman `app.<funcionalidad>.<qué>`, con etiquetas de pocos valores
posibles (un estado, nunca un id ni un email).

### 3. Logs en JSON por la salida estándar

- **En producción**, `logging.structured.format.console: ecs` (Elastic Common Schema): una línea JSON
  por evento, con la hora, el nivel, el logger, el mensaje, el nombre y la versión del servicio, y
  el `requestId`. Ninguna plataforma de logs (Loki, Elastic, CloudWatch, Datadog) necesita parsear
  texto.
- **Sin archivo:** en un contenedor, el log es la salida estándar, y la plataforma lo recoge y lo
  rota. Un archivo dentro del contenedor se pierde con él.
- **En `dev`**, el texto de siempre en la consola y en `logs/app.log`, con el `requestId` entre
  corchetes.
- **`RequestIdFilter`** (en `shared.web`, antes que Spring Security):
  - cada petición lleva un `requestId` en el MDC y en la cabecera `X-Request-Id` de la respuesta;
  - si la petición ya trae una `X-Request-Id` (la pone un balanceador o un gateway), se respeta,
    siempre que tenga una forma razonable, para que no inyecte texto en los logs;
  - el MDC no pasa a otros hilos: los listeners de eventos no tienen `requestId`.
- Sigue vigente lo de la fase 4: **nunca tokens ni emails en los logs**.
- Los tests corren con la configuración de producción, así que su log también es JSON. Para
  comprobar un mensaje se lee su campo `message` (`support.TestLogs`).

**Trazas distribuidas:** cuando haya varios servicios que se llamen entre sí, se agrega Micrometer
Tracing con OpenTelemetry. Su `traceId` viaja entre servicios y reemplaza a `requestId`. Hoy, con un
solo servicio, sería una dependencia y un colector más sin beneficio.

### 4. Detrás de un proxy

`server.forward-headers-strategy: native`: Tomcat respeta `X-Forwarded-Proto`, `-Host` y `-For` de
los proxies de redes internas. Así, la cabecera `Location` de un `201 Created` dice `https://` y el
host público, y los logs ven la IP real del cliente.

### 5. Imagen Docker

- **Empaqueta el jar que ya probó `verify`; no compila dentro de Docker.** Los tests necesitan
  Docker (Testcontainers), y lo que se despliega debe ser exactamente lo que pasó los tests. En el
  CI: `./mvnw verify` y después `docker build`.
- **Dos etapas:**
  - La primera separa el jar en capas con `java -Djarmode=tools ... extract --layers`. Las
    dependencias cambian poco y la aplicación cambia en cada commit, así que una versión nueva
    solo sube la capa de la aplicación.
  - La segunda es la imagen final: `eclipse-temurin:25-jre`, sin JDK ni Maven.
- **Usuario sin privilegios** (`app`, uid de sistema): si alguien llegara a ejecutar código en la
  aplicación, no sería root.
- **Memoria:** `-XX:MaxRAMPercentage=75` (la JVM se ajusta al límite del contenedor) y
  `-XX:+ExitOnOutOfMemoryError` (sin memoria, termina y el orquestador la reinicia, en vez de seguir
  a medias).
- `.dockerignore` solo deja pasar `target/*.jar`: ni `.env`, ni `logs/`, ni el código entran en el
  contexto de build.
- Sin `HEALTHCHECK` en la imagen: el orquestador usa las sondas HTTP del 8081.
- **Apagado ordenado:** Spring Boot ya lo hace por defecto. Al recibir SIGTERM deja de aceptar
  peticiones, termina las que están en curso (hasta 30 s) y cierra.

Queda para cuando haga falta: el *AOT cache* de Java 25 (`-XX:AOTCache`), que acorta el arranque,
y una imagen *distroless*.

### 6. Integración continua y dependencias

**GitHub Actions** (`.github/workflows/ci.yml`), en cada push a `main` y en cada pull request:

1. JDK 25 (Temurin), con la caché de Maven.
2. `./mvnw verify`: enforcer, todos los tests (Testcontainers usa el Docker del runner), ArchUnit,
   Spotless y JaCoCo. Es el mismo comando que en local.
3. Si falla, sube los reportes de los tests; si pasa, el de cobertura.
4. `docker build`, para comprobar que la imagen se construye. **No la publica:** el registro
   (GHCR, ECR, Artifact Registry...) depende de dónde se despliegue.

Además:

- `permissions: contents: read`: el workflow no puede escribir en el repositorio.
- Un push nuevo a la misma rama cancela el build anterior.
- `mvnw` tiene permiso de ejecución en git (`100755`), o el runner de Linux no podría ejecutarlo.

**Dependabot** (`.github/dependabot.yml`) abre cada semana pull requests con las versiones nuevas
de Maven, de las actions, de la imagen base y de las imágenes de `compose.yaml`. Spring se agrupa
en un solo pull request. El CI de cada pull request dice si la actualización rompe algo. Las
actions se fijan por versión mayor (`@v7`) y Dependabot las mantiene al día. Una organización
que exija fijarlas por SHA lo cambia aquí.

## Consecuencias

- Un orquestador puede arrancar, sondear, enrutar y reiniciar la aplicación, y Prometheus puede
  medirla sin configuración extra.
- El puerto 8081 es un requisito de despliegue: **debe quedar dentro de la red interna**.
- Hay un contexto de Spring más en los tests (`ActuatorIntegrationTest`, con servidores de verdad
  en puertos aleatorios), unos segundos más de build.
- Leer los logs de los tests en la consola es menos cómodo (son JSON). A cambio, se prueba el
  formato de producción.

## Alternativas descartadas

- **Actuator en el mismo puerto, con token:** las sondas y Prometheus tendrían que conseguir un
  token de Auth0, y un error de configuración dejaría las métricas públicas.
- **Compilar dentro de Docker** (`FROM maven ... RUN mvn package`): sin tests (necesitan Docker), o
  con Docker dentro de Docker. Además, construiría dos veces lo que el CI ya construyó.
- **Buildpacks** (`spring-boot:build-image`): generan una buena imagen sin Dockerfile, pero menos
  explícita de leer y de ajustar. Se puede cambiar sin afectar al código.
- **Logstash/GELF** en lugar de ECS: los tres los trae Spring Boot. ECS es el que entienden más
  plataformas sin configuración.
