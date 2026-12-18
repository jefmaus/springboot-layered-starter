# ADR 0004: Java 25 y calidad en el build

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto

Sobre la plantilla van a trabajar varias personas e IAs. Sin herramientas que lo controlen, el
formato, la versión de Java y la cobertura de tests se van desviando, y las revisiones se gastan en
discutir espacios en lugar de comportamiento.

## Decisión

1. **Java 25 (LTS).** `maven-enforcer-plugin` exige Java ≥ 25, Maven ≥ 3.9 y que no haya
   dependencias repetidas en el `pom.xml`. Si algo no se cumple, el build falla con un mensaje
   claro, en lugar de un error de compilación difícil de entender.
2. **Formato automático: Spotless + Palantir Java Format.** Palantir es el estilo de
   google-java-format, con 4 espacios, líneas de 120 columnas y mejor formato para lambdas y
   streams.
   - `spotless:check` se ejecuta en `verify`: si el código no está formateado, el build falla.
     `./mvnw spotless:apply` lo arregla.
   - También quita los imports sin usar y los espacios al final de línea, y asegura el salto de
     línea final.
   - `// spotless:off` y `// spotless:on` desactivan el formato en un bloque donde el formato manual
     se lee mejor (por ejemplo, la tabla de capas de `ArchitectureTest`). Úsalos poco.
   - No se usa `formatAnnotations`, porque pondría en la misma línea que el método las anotaciones
     de Bean Validation que también son `TYPE_USE`, como `@AssertTrue`.
   - `.editorconfig` y `.gitattributes` (`eol=lf`) evitan que el IDE y git peleen con el
     formateador en Windows, cuando `core.autocrlf=true`.
3. **Cobertura mínima con JaCoCo: 80 % de las líneas del total.**
   - Se excluyen `Application` y los `*DemoDataLoader`.
   - Por debajo del mínimo, `verify` falla. El reporte queda en `target/site/jacoco/index.html`.
   - El 80 % es un piso, no un objetivo: un test vale por lo que comprueba (los de `orders` son el
     modelo).
4. **`spring-boot-configuration-processor`** genera los metadatos de las propiedades `app.*` (ADR
   0003).

## Alternativas consideradas

- **Java 21.** También es LTS, pero 25 es la LTS actual y Spring Boot 4 la soporta.
- **Checkstyle.** Señala los problemas de formato, pero no los arregla. Spotless los arregla solo.
- **google-java-format.** Usa 2 espacios y aprieta mucho las lambdas. Palantir es su variante con
  4 espacios y 120 columnas.
- **Un umbral de cobertura más alto (90 % o más).** Empuja a escribir tests que solo suben el
  número.

## Consecuencias

- El primer formateo cambió todos los archivos. Por eso fue en su propio commit, para no mezclarlo
  con los cambios funcionales.
- Se necesita un JDK 25 o superior. Con un JDK más nuevo, Maven compila con `--release 25`.
  JaCoCo 0.8.16 y Palantir funcionan con JDK 26.
