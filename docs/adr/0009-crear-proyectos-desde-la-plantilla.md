# ADR 0009: Crear proyectos desde la plantilla y skill `new-feature`

- **Estado:** aceptada
- **Fecha:** 2026-12-11

## Contexto

La plantilla existe para que cada backend nuevo empiece con esta arquitectura, también cuando lo
desarrolla una IA. Copiarla a mano exige cambiar el paquete `com.example.app` en cientos de
archivos y carpetas, y también el nombre del artefacto, la audiencia de los tokens (en tres
sitios que tienen que coincidir), el título del API y la documentación. Es fácil olvidar uno: el
proyecto compila, pero en `dev` rechaza todos los tokens, o la documentación habla de otra
aplicación.

Además, la receta para agregar una funcionalidad ocupa varias páginas de `CLAUDE.md`. Una IA la
sigue mejor como una lista de pasos que se invoca cuando hace falta.

## Decisión

### 1. Un script en Java de un solo archivo

`java scripts/InitProject.java --name <nombre> --package <paquete> [--group] [--target] [--no-git]`

- **Java y no un arquetipo de Maven, cookiecutter ni Yeoman:** el único requisito es el JDK 25,
  que el proyecto ya necesita. Java ejecuta un archivo fuente sin compilarlo antes
  (`java Archivo.java`), así que funciona igual en Windows, Linux y macOS, sin Python ni Node.
- **Copia a otra carpeta en lugar de modificar la plantilla en su sitio:** la plantilla queda
  intacta y se puede usar otra vez. Si falla a mitad, basta con borrar la carpeta nueva.
- **Qué cambia:**
  - el paquete, en el código y en las carpetas;
  - el nombre `springboot-layered-starter` en todos los archivos de texto: artefacto, aplicación,
    audiencia `<nombre>-api`, título del API, imagen y documentación;
  - el groupId (por defecto, el paquete sin su última parte).

  Es un reemplazo de texto literal. El nombre y el paquete de la plantilla son únicos, así que no
  hay falsos positivos.
- **Qué no copia:**
  - lo que se genera (`target`, `logs`);
  - lo de cada máquina (`.idea`, `.claude/settings.local.json`, `.env`);
  - la historia de git de la plantilla;
  - el propio script, su test y este ADR.

  En el proyecto nuevo, la numeración de los ADRs sigue en 0009.
- **Valida la entrada:**
  - el nombre debe ir en kebab-case;
  - el paquete debe tener dos partes o más, sin palabras reservadas;
  - el destino no puede tener contenido ni estar dentro de la plantilla.
- **`git init`, pero sin commit:** el primer commit lo hace la persona, con su autor y después de
  ver `./mvnw verify` en verde. `mvnw` queda ejecutable en el índice de git, para la CI en Linux.

### 2. Documentación con partes que solo son de la plantilla

`README.md` y `CLAUDE.md` marcan así lo que solo tiene sentido en la plantilla: la hoja de ruta,
«Crear un proyecto nuevo» y el «Plantilla base...».

```markdown
<!-- plantilla:inicio --> ... <!-- plantilla:fin -->
```

El texto que lo sustituye en el proyecto va en un comentario, `<!-- proyecto: ... -->`. El script
quita esos bloques y activa esos comentarios, así que el proyecto nuevo no habla de sí mismo como
si fuera una plantilla. En GitHub los comentarios no se ven, y la plantilla se lee normal.

### 3. Las funcionalidades de ejemplo se copian

`orders`, `products` y `notifications` llegan al proyecto nuevo:

- son el modelo que siguen `CLAUDE.md` y la skill;
- con ellas, el primer `./mvnw verify` comprueba que todo funciona con el nombre y el paquete
  nuevos.

Se borran cuando ya hay funcionalidades propias (README, «Crear un proyecto nuevo»). Un
`--minimal` que las quitara obligaría a mantener una segunda variante de la plantilla, con sus
propias migraciones, tests y documentación, y probarla en cada build. No compensa.

### 4. El script se prueba en cada build

`InitProjectTest` (paquete `template`, que el script no copia):

- genera un proyecto en una carpeta temporal;
- comprueba que no queda ningún rastro del nombre, del paquete ni de las marcas de la plantilla;
- prueba los errores de la entrada.

Si alguien agrega un archivo que el script no adapta, el build de la plantilla falla. No se
compila ni se prueba el proyecto generado en cada build, porque duplicaría el tiempo del build.
Eso se hizo al crear el script: un `verify` completo del proyecto generado y un arranque en `dev`
con tokens del emisor de desarrollo.

### 5. Skill `new-feature` para Claude Code

`.claude/skills/new-feature/SKILL.md` (`/new-feature <descripción>`) no repite `CLAUDE.md`, que
sigue siendo la fuente de las reglas. Es el orden de trabajo:

1. decidir el agregado, sus reglas y la tabla de permisos por rol;
2. leer los archivos de `orders` que sirven de modelo;
3. escribir capa por capa;
4. escribir los tests;
5. documentar;
6. `./mvnw verify`.

Termina con una lista de los errores frecuentes. Viaja con el proyecto (el script la copia), igual
que `CLAUDE.md`.

## Consecuencias

- Crear un proyecto tarda segundos y el resultado pasa `verify` sin tocar nada.
- Si un archivo escribe el nombre o el paquete de otra forma (por ejemplo, `com_example_app` o
  `SpringbootLayeredStarter`), el script no lo adapta y `InitProjectTest` no lo detecta. Si una
  configuración necesita esa forma, se agrega a los dos.
- Las mejoras que se hagan después en la plantilla no llegan solas a los proyectos ya creados. Se
  llevan a mano, guiándose por el historial de git de la plantilla y por sus ADRs.
