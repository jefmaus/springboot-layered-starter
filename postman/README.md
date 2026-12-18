# Postman

Todos los endpoints del backend, en orden, con la comprobación del código de respuesta en cada
petición (pestaña **Tests**).

| Archivo | Qué es |
|---|---|
| `springboot-layered-starter.postman_collection.json` | La colección: 66 peticiones en 6 carpetas |
| `local.postman_environment.json` | El entorno local: `baseUrl` (8080) y `managementUrl` (8081, Actuator) |

## Cómo usarla

1. Levanta el entorno: `docker compose up -d` y `./mvnw spring-boot:run` (perfil `dev`, que crea
   los usuarios de prueba `admin/admin`, `customer/customer` y `consultant/consultant`).
2. En Postman: **Import** y arrastra los dos archivos. Arriba a la derecha, elige el entorno
   «springboot-layered-starter · local (dev)».
3. Ejecuta la colección entera con el **Runner** (clic derecho en la colección → *Run collection*),
   o carpeta por carpeta, de arriba abajo.

Los logins de la carpeta **01** guardan los tokens en las variables de la colección
(`adminToken`, `customerToken`, `consultantToken`, `luisToken`). Las demás peticiones los usan
solas, en **Authorization → Bearer Token**. También guardan los ids que se crean: `orderId`,
`keyboardId`, `luisId` y otros. Cada token vale 12 horas; si caduca, vuelve a ejecutar la
carpeta 01.

Se puede repetir: los SKU llevan la hora, y crear a `luis` la segunda vez responde 409, que la
colección da por bueno.

## Carpetas

| Carpeta | Qué prueba |
|---|---|
| 01 · Login | Login de cada rol, alta de `luis` (otro CUSTOMER, para lo ajeno), 401 y 400 |
| 02 · Usuarios | Perfil propio; listar, ver, crear, cambiar roles, deshabilitar y habilitar (ADMIN); 400, 401, 403, 404, 409 y 422 |
| 03 · Catálogo de productos | Crear, listar, ver y errores (ADMIN cambia el catálogo; los demás solo lo ven) |
| 04 · Órdenes | Crear, ver, listar, filtrar, confirmar y cancelar, rol por rol; lo ajeno es 404; errores 400, 403, 404, 409 y 422 |
| 05 · Seguridad del token | Sin token y con un token inválido → 401; cabecera `X-Request-Id` |
| 06 · Documentación y operación | OpenAPI (solo `dev`) y Actuator: health, liveness, readiness, info y Prometheus |

Al agregar un endpoint, agrégalo también aquí y en `requests.http`.
