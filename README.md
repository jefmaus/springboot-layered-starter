# springboot-layered-starter

<!-- plantilla:inicio -->
Plantilla base para backends **Spring Boot** de tamaño mediano o grande:
<!-- plantilla:fin -->
<!-- proyecto: Backend **Spring Boot** de tamaño mediano o grande: -->

- arquitectura en capas **organizada por funcionalidad**;
- un model rico en Java puro;
- errores con ProblemDetail;
- listados paginados por un camino de solo lectura;
- configuración segura por defecto;
- seguridad de empresa: login con usuario y contraseña que devuelve un JWT, usuarios y roles propios, permisos por caso de uso y
  auditoría;
- funcionalidades que se comunican por una API pública y por eventos que no se pierden (outbox con
  Spring Modulith), integraciones HTTP con timeouts y reintentos, y tareas programadas;
- lista para operar: sondas de health, métricas para Prometheus, logs JSON, imagen Docker y CI;
- reglas de arquitectura, formato y cobertura comprobadas en cada build.

<!-- plantilla:inicio -->
Está pensada como punto de partida para proyectos nuevos, también los que se desarrollan con
ayuda de una IA: ver [Crear un proyecto nuevo](#crear-un-proyecto-nuevo).
<!-- plantilla:fin -->

Las convenciones y las recetas para agregar funcionalidades y listados están en
[CLAUDE.md](CLAUDE.md). Con Claude Code, la skill `/new-feature` las sigue paso a paso.

## Requisitos

- **JDK 25** o superior.
- **Docker** (por ejemplo, Docker Desktop) encendido: los tests usan un PostgreSQL real en un
  contenedor, y el entorno de desarrollo (la base y un servidor de correo de
  prueba) es un `compose.yaml`.
- Nada más: Maven viene con el wrapper.

<!-- plantilla:inicio -->
## Crear un proyecto nuevo

Desde esta carpeta, con JDK 25:

```bash
java scripts/InitProject.java --name billing-service --package com.acme.billing
```

[scripts/InitProject.java](scripts/InitProject.java) copia la plantilla a `../billing-service`
(otra carpeta con `--target`). Cambia el paquete `com.example.app` por el tuyo (también las
carpetas), el nombre del artefacto, de la aplicación y de la imagen,
y el groupId (por defecto, el paquete sin su última parte; otro con `--group`). Después hace
`git init`. No copia `.git`, `target`, `logs` ni la configuración local del IDE o de Claude Code.

El proyecto nuevo trae las funcionalidades de ejemplo (`orders`, `products`, `notifications`): son
el modelo que siguen `CLAUDE.md` y la skill `/new-feature`. Bórralas cuando tengas las tuyas, junto
con sus migraciones (`V3__products_create_tables.sql` y `V4__orders_create_tables.sql`) si la base
todavía no está en producción (si ya lo está, con una migración nueva que borre sus tablas).

```bash
cd ../billing-service
./mvnw verify                      # todo en verde (necesita Docker)
git commit -m "Proyecto inicial"
```

Los detalles están en el [ADR 0009](docs/adr/0009-crear-proyectos-desde-la-plantilla.md).
<!-- plantilla:fin -->

## Arrancar

```bash
./mvnw verify            # tests (contra PostgreSQL en Docker, incluida la arquitectura), formato y cobertura
docker compose up -d     # PostgreSQL 19 (:5432) y Mailpit (:8025), solo en 127.0.0.1
./mvnw spring-boot:run   # http://localhost:8080 con el perfil dev
```

Todo el API necesita un token, salvo el login. En desarrollo hay tres usuarios de prueba
(usuario = contraseña): `admin`, `customer` y `consultant`.

```bash
TOKEN=$(curl -s -H "Content-Type: application/json" -d '{"username":"customer","password":"customer"}' \
  http://localhost:8080/api/auth/login | jq -r .accessToken)
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/orders
```

En **Postman**: `POST http://localhost:8080/api/auth/login` con el cuerpo (raw, JSON)
`{"username": "admin", "password": "admin"}`. Copia el `accessToken` de la respuesta y pégalo en
las demás peticiones, en **Authorization → Bearer Token**. Vale 12 horas.

- Swagger UI: http://localhost:8080/swagger-ui.html (solo con el perfil `dev`; el botón
  «Authorize» recibe el token)
- Peticiones de ejemplo, empezando por el login: [requests.http](requests.http), o la colección de
  Postman con todos los endpoints: [postman/](postman/README.md)
- Emails enviados (confirmaciones y cancelaciones de órdenes): http://localhost:8025 (Mailpit)
- Consola SQL: `docker compose exec postgres psql -U app`
- Parar el entorno: `docker compose down` (con `-v` también borra los datos)

## Perfiles

| Perfil | Cómo se activa | Qué trae |
|---|---|---|
| ninguno (producción) | `java -jar target/*.jar` con `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` y `APP_SECURITY_JWT_SECRET` | Configuración segura: sin Swagger, sin usuarios de prueba ni datos de ejemplo, CORS cerrado, sin credenciales en el código y los emails solo en el log (se encienden con `APP_NOTIFICATIONS_EMAIL_ENABLED=true` y `APP_NOTIFICATIONS_EMAIL_BASE_URL`). Sin las variables obligatorias, no arranca |
| `dev` | `./mvnw spring-boot:run`, o `SPRING_PROFILES_ACTIVE=dev` en el IDE | La base y Mailpit de `compose.yaml`, una clave de desarrollo para los tokens, Swagger UI, log de SQL, CORS para `localhost:3000`, `4200` y `5173`, los usuarios de prueba (`admin/admin`, `customer/customer`, `consultant/consultant`), productos y órdenes de ejemplo |

Si te olvidas del perfil, la aplicación arranca en el modo seguro, nunca al revés.

## Seguridad

La aplicación tiene su propio login: `POST /api/auth/login` comprueba el usuario y la contraseña
(guardada como hash BCrypt) y devuelve un JWT firmado (HS256) que vale 12 horas
(`app.security.jwt.ttl`). Ese token va en
cada petición: `Authorization: Bearer <token>`. En cada petición se cargan de la base el usuario y
sus roles: un cambio de roles o un bloqueo vale al instante. Fuera de `/api` solo responden
Actuator (en el puerto 8081), `/error` y Swagger (en `dev`); cualquier otra ruta se niega, aunque
haya token.

| Rol | Órdenes | Productos | Usuarios |
|---|---|---|---|
| `ADMIN` | todo | crear, editar y retirar | crear, listar, cambiar roles, deshabilitar y habilitar |
| `CONSULTANT` | ver y listar todas, sin cambiar nada | ver y listar | solo su perfil |
| `CUSTOMER` | crear, y ver, listar y cancelar las suyas | ver y listar | solo su perfil |

Un usuario puede tener varios roles. Confirmar una orden es solo de `ADMIN`. Los roles están en la
tabla `roles` (la llena la migración de users). Los usuarios los crea un `ADMIN` con `POST /api/users`.

**Usuarios de prueba** (solo para probar el backend): `users/demo/TestUsersLoader` crea
`admin/admin`, `customer/customer` y `consultant/consultant` al arrancar, si
`app.users.test-users.enabled=true` (encendido solo en `application-dev.yml`). **Antes de ir a
producción, bórralo** junto con su test y las líneas `test-users` de los `application*.yml`; la
clase lo explica paso a paso.

**En producción:**

1. `APP_SECURITY_JWT_SECRET`: una clave aleatoria de al menos 32 caracteres (por ejemplo,
   `openssl rand -base64 48`), guardada como secreto. Sin ella la aplicación no arranca.
   Cambiarla obliga a todos a iniciar sesión otra vez.
2. El primer `ADMIN` se crea a mano en la base (los demás, con `POST /api/users`):

   ```sql
   create extension if not exists pgcrypto;  -- para crypt(): un hash BCrypt que la aplicación entiende
   with admin as (
     insert into users (id, username, password_hash, email, enabled, created_at, created_by, updated_by, updated_at, version)
     values (gen_random_uuid(), 'root', '{bcrypt}' || crypt('<contraseña larga>', gen_salt('bf', 10)),
             null, true, now(), 'system', 'system', now(), 0)
     returning id)
   insert into user_roles (user_id, role) select id, 'ADMIN' from admin;
   ```
3. Limita los intentos de `POST /api/auth/login` en el balanceador o API gateway (por IP): la
   aplicación no lo hace.

Los detalles, y lo que se tomó y se cambió del curso de Spring Security de Platzi, están en el
[ADR 0010](docs/adr/0010-login-propio-con-jwt.md) (login y tokens) y en el
[ADR 0006](docs/adr/0006-seguridad-auth0-usuarios-y-roles-propios.md) (permisos y auditoría).

## Base de datos

El esquema lo crea y versiona Flyway con las migraciones de
[src/main/resources/db/migration](src/main/resources/db/migration). Hibernate solo comprueba que
las entities coinciden con las tablas. Una migración ya aplicada nunca se edita: cada cambio va en
una migración nueva. Ver [ADR 0005](docs/adr/0005-postgresql-flyway-y-testcontainers.md).

## Eventos e integraciones

Cuando una orden se confirma o se cancela, `orders` publica un evento. Spring Modulith lo guarda en
la tabla `event_publication` en la misma transacción, y `notifications` lo recibe después del commit
y envía el email. Si el proveedor de correo falla, la orden no se revierte: el evento queda FAILED
y se reintenta cada 5 minutos. Las órdenes PENDING de más de 48 h caducan solas. Ver
[ADR 0007](docs/adr/0007-comunicacion-entre-funcionalidades-eventos-e-integraciones.md).

## Producción: imagen, sondas y logs

```bash
./mvnw verify                                       # el jar que pasó los tests
docker build -t springboot-layered-starter .        # lo empaqueta: en capas, sin root
docker run -p 8080:8080 \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://<host>:5432/<base> \
  -e SPRING_DATASOURCE_USERNAME=... -e SPRING_DATASOURCE_PASSWORD=... \
  -e APP_SECURITY_JWT_SECRET=... \
  springboot-layered-starter
```

| Puerto | Para qué | ¿Se publica? |
|---|---|---|
| 8080 | el API (todo exige token) | sí, detrás del balanceador |
| 8081 | Actuator: `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/info` y `/actuator/prometheus`, sin token | **nunca**: solo para el orquestador y Prometheus, dentro de la red interna |

- **Logs:** JSON (Elastic Common Schema) por la salida estándar, una línea por evento, con el
  `requestId` de cada petición (cabecera `X-Request-Id`). Nunca tokens ni emails.
- **Alerta mínima:** `app_events_publications{status="failed"} > 0` durante 15 minutos (avisos que
  no salen).
- **CI:** [.github/workflows/ci.yml](.github/workflows/ci.yml) ejecuta `./mvnw verify` y
  `docker build` en cada push y pull request. Dependabot propone las actualizaciones cada semana.

Los detalles están en el [ADR 0008](docs/adr/0008-observabilidad-imagen-docker-y-ci.md).

## Formato

El formato lo aplica Spotless (Palantir Java Format), y `verify` falla si el código no está
formateado. Para arreglarlo:

```bash
./mvnw spotless:apply
```

## Estructura

```
com.example.app
├── orders/          funcionalidad de referencia (api · controller · service · model · repository · entity · dto · job · ...)
├── products/        catálogo de productos
├── notifications/   emails: escucha los eventos de orders (listener) y habla con el proveedor (client)
├── users/           usuarios y roles
└── shared/          lo común: value objects, paginación, excepciones base, handler de errores, seguridad, configuración
```

Los detalles están en [CLAUDE.md](CLAUDE.md), y las decisiones de diseño en [docs/adr](docs/adr).

<!-- plantilla:inicio -->
## Estado

Completa: las 14 fases de la [hoja de ruta](CLAUDE.md#hoja-de-ruta-de-la-plantilla).
<!-- plantilla:fin -->
