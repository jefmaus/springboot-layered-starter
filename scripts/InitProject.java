import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Crea un proyecto nuevo a partir de esta plantilla, con su propio nombre y paquete.
 *
 * Desde la carpeta de la plantilla, con JDK 25 (no hace falta compilar nada):
 *
 *   java scripts/InitProject.java --name billing-service --package com.acme.billing
 *   java scripts/InitProject.java --name billing-service --package com.acme.billing --group com.acme --target D:/proyectos/billing-service
 *
 * Qué hace:
 *   1. Copia la plantilla a --target (por defecto, una carpeta hermana con el nombre del
 *      proyecto). No copia lo que se genera o es de cada máquina: .git, target,
 *      logs, .idea, .claude/settings.local.json...; ni este script ni su
 *      test.
 *   2. Cambia el paquete com.example.app por --package, en el código y en las
 *      carpetas.
 *   3. Cambia el nombre springboot-layered-starter por --name: artefacto de Maven,
 *      spring.application.name, audiencia de los tokens (<name>-api), título del
 *      API, imagen Docker y documentación. El groupId pasa a ser --group (por defecto, el
 *      paquete sin su último segmento).
 *   4. En README.md y CLAUDE.md, quita los bloques que solo tienen sentido en la
 *      plantilla (<!-- plantilla:inicio --> ... <!-- plantilla:fin -->) y activa
 *      los del proyecto (<!-- proyecto: texto -->).
 *   5. git init y git add, con mvnw ejecutable. No hace el primer commit:
 *      eso lo decide quien crea el proyecto. --no-git lo salta.
 *
 * Después: cd <target>, ./mvnw verify (necesita Docker) y, para desarrollar,
 * docker compose up -d y ./mvnw spring-boot:run.
 *
 * Lo prueba InitProjectTest en cada build de la plantilla: genera un proyecto y comprueba
 * que no queda rastro del nombre ni del paquete de la plantilla.
 */
public class InitProject {

    static final String TEMPLATE_NAME = "springboot-layered-starter";
    static final String TEMPLATE_PACKAGE = "com.example.app";
    static final String TEMPLATE_GROUP = "com.example";

    /** Carpetas que no se copian, estén donde estén: se generan o son de cada máquina. */
    static final Set<String> EXCLUDED_DIRECTORIES = Set.of(".git", "target", "logs", ".idea", ".vscode", "node_modules");

    /** Rutas (relativas a la plantilla) que no se copian. */
    static final Set<String> EXCLUDED_PATHS = Set.of(
            ".mvn/wrapper/maven-wrapper.jar", // lo descarga ./mvnw la primera vez
            ".claude/settings.local.json", // los permisos locales de cada persona
            "HELP.md",
            ".env",
            "scripts/InitProject.java", // este script: solo sirve en la plantilla
            "docs/adr/0009-crear-proyectos-desde-la-plantilla.md", // su ADR
            "docs/presentacion", // la presentación de la plantilla
            "src/test/java/com/example/app/template"); // su test

    static final Pattern NAME = Pattern.compile("[a-z][a-z0-9]*(-[a-z0-9]+)*");
    static final Pattern PACKAGE = Pattern.compile("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+");
    static final Set<String> JAVA_KEYWORDS = Set.of(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
            "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "goto", "if",
            "implements", "import", "instanceof", "int", "interface", "long", "native", "new", "package", "private",
            "protected", "public", "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
            "throw", "throws", "transient", "try", "void", "volatile", "while", "true", "false", "null", "var",
            "record", "yield");

    static final Pattern TEMPLATE_BLOCK =
            Pattern.compile("[ \\t]*<!-- plantilla:inicio -->.*?<!-- plantilla:fin -->[ \\t]*\\R?", Pattern.DOTALL);
    static final Pattern PROJECT_LINE = Pattern.compile("<!-- proyecto: (.*?) -->");

    public static void main(String[] args) {
        try {
            run(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            System.err.println();
            System.err.println("Uso: java scripts/InitProject.java --name <nombre-del-proyecto> --package <paquete.java>");
            System.err.println("                 [--group <groupId>] [--target <carpeta>] [--no-git]");
            System.err.println("Ejemplo: java scripts/InitProject.java --name billing-service --package com.acme.billing");
            System.exit(2);
        } catch (IOException | UncheckedIOException e) {
            System.err.println("Error de archivos: " + e.getMessage());
            System.exit(1);
        }
    }

    static void run(String[] args) throws IOException {
        Map<String, String> options = parse(args);
        String name = required(options, "name");
        String javaPackage = required(options, "package");
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("--name debe ir en minúsculas, con letras, números y guiones (kebab-case),"
                    + " por ejemplo billing-service; se recibió '" + name + "'");
        }
        if (!PACKAGE.matcher(javaPackage).matches()) {
            throw new IllegalArgumentException("--package debe ser un paquete Java en minúsculas con al menos dos partes,"
                    + " por ejemplo com.acme.billing; se recibió '" + javaPackage + "'");
        }
        for (String segment : javaPackage.split("\\.")) {
            if (JAVA_KEYWORDS.contains(segment)) {
                throw new IllegalArgumentException("--package no puede contener la palabra reservada '" + segment + "'");
            }
        }
        String group = options.getOrDefault("group", javaPackage.substring(0, javaPackage.lastIndexOf('.')));
        if (!PACKAGE.matcher(group).matches() && !group.matches("[a-z][a-z0-9_]*")) {
            throw new IllegalArgumentException("--group debe ser un groupId de Maven, por ejemplo com.acme");
        }

        Path template = Path.of("").toAbsolutePath();
        requireTemplate(template);
        Path target = Path.of(options.getOrDefault("target", template.resolveSibling(name).toString()))
                .toAbsolutePath()
                .normalize();
        if (target.startsWith(template)) {
            throw new IllegalArgumentException("--target no puede estar dentro de la plantilla: " + target);
        }
        if (Files.exists(target) && !isEmptyDirectory(target)) {
            throw new IllegalArgumentException("la carpeta de destino ya existe y no está vacía: " + target);
        }

        System.out.println("Creando " + name + " (paquete " + javaPackage + ", groupId " + group + ") en " + target);
        String packagePath = javaPackage.replace('.', '/');
        Map<String, String> replacements = new LinkedHashMap<>();
        replacements.put(TEMPLATE_PACKAGE, javaPackage);
        replacements.put(TEMPLATE_PACKAGE.replace('.', '/'), packagePath);
        replacements.put(TEMPLATE_NAME, name);

        List<Path> files = filesToCopy(template);
        int changed = 0;
        for (Path file : files) {
            String relative = slashes(template.relativize(file));
            Path destination = target.resolve(relative.replace(
                    "/" + TEMPLATE_PACKAGE.replace('.', '/') + "/", "/" + packagePath + "/"));
            Files.createDirectories(destination.getParent());
            byte[] bytes = Files.readAllBytes(file);
            String text = utf8(bytes);
            if (text == null) {
                Files.write(destination, bytes); // binario: tal cual
                continue;
            }
            String result = text;
            for (Map.Entry<String, String> replacement : replacements.entrySet()) {
                result = result.replace(replacement.getKey(), replacement.getValue());
            }
            if (relative.equals("pom.xml")) {
                result = result.replaceFirst(
                        "<groupId>" + Pattern.quote(TEMPLATE_GROUP) + "</groupId>",
                        Matcher.quoteReplacement("<groupId>" + group + "</groupId>"));
            }
            if (relative.endsWith(".md") && result.contains("<!-- p")) {
                result = PROJECT_LINE.matcher(TEMPLATE_BLOCK.matcher(result).replaceAll(""))
                        .replaceAll(match -> Matcher.quoteReplacement(match.group(1)));
                // Sin los bloques quedan líneas en blanco de más
                result = result.replaceAll("\\R([ \\t]*\\R){2,}", "\n\n").stripTrailing() + "\n";
            }
            if (!result.equals(text)) {
                changed++;
            }
            Files.writeString(destination, result, StandardCharsets.UTF_8);
        }
        target.resolve("mvnw").toFile().setExecutable(true, false);
        System.out.println("  " + files.size() + " archivos copiados, " + changed + " adaptados al proyecto");

        if (!options.containsKey("no-git")) {
            initGit(target);
        }
        System.out.println();
        System.out.println("Listo. Siguientes pasos:");
        System.out.println("  cd " + target);
        System.out.println("  ./mvnw verify                 # todo en verde (necesita Docker)");
        System.out.println("  git commit -m \"Proyecto inicial\"");
        System.out.println("  docker compose up -d && ./mvnw spring-boot:run");
        System.out.println("Login de prueba: admin/admin (quita TestUsersLoader antes de producción, ver README).");
    }

    static Map<String, String> parse(String[] args) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (!arg.startsWith("--")) {
                throw new IllegalArgumentException("argumento inesperado: " + arg);
            }
            String key = arg.substring(2);
            if (key.equals("no-git")) {
                options.put(key, "true");
            } else if (Set.of("name", "package", "group", "target").contains(key) && i + 1 < args.length) {
                options.put(key, args[++i].trim());
            } else {
                throw new IllegalArgumentException("opción desconocida o sin valor: " + arg);
            }
        }
        return options;
    }

    static String required(Map<String, String> options, String key) {
        String value = options.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("falta --" + key);
        }
        return value;
    }

    static void requireTemplate(Path template) throws IOException {
        Path pom = template.resolve("pom.xml");
        Path application = template.resolve("src/main/java/" + TEMPLATE_PACKAGE.replace('.', '/') + "/Application.java");
        if (!Files.exists(pom)
                || !Files.readString(pom).contains("<artifactId>" + TEMPLATE_NAME + "</artifactId>")
                || !Files.exists(application)) {
            throw new IllegalArgumentException(
                    "ejecútalo desde la carpeta raíz de la plantilla " + TEMPLATE_NAME + " (no se encontró aquí: " + template
                            + ")");
        }
    }

    /** Los archivos de la plantilla que se copian. No entra en las carpetas excluidas (.git puede ser enorme). */
    static List<Path> filesToCopy(Path template) throws IOException {
        List<Path> files = new ArrayList<>();
        Files.walkFileTree(template, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
                return directory.equals(template) || isCopied(template.relativize(directory))
                        ? FileVisitResult.CONTINUE
                        : FileVisitResult.SKIP_SUBTREE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                if (attributes.isRegularFile() && isCopied(template.relativize(file))) {
                    files.add(file);
                }
                return FileVisitResult.CONTINUE;
            }
        });
        files.sort(null);
        return files;
    }

    static boolean isCopied(Path relative) {
        String path = slashes(relative);
        for (Path part : relative) {
            if (EXCLUDED_DIRECTORIES.contains(part.toString())) {
                return false;
            }
        }
        if (path.endsWith(".iml")) {
            return false;
        }
        return EXCLUDED_PATHS.stream().noneMatch(excluded -> path.equals(excluded) || path.startsWith(excluded + "/"));
    }

    static boolean isEmptyDirectory(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return false;
        }
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.findAny().isEmpty();
        }
    }

    /** El contenido como texto UTF-8, o null si es un archivo binario. */
    static String utf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    static String slashes(Path path) {
        return path.toString().replace('\\', '/');
    }

    static void initGit(Path target) {
        List<List<String>> commands = new ArrayList<>();
        commands.add(List.of("git", "init", "--quiet", "--initial-branch=main"));
        commands.add(List.of("git", "add", "--all"));
        commands.add(List.of("git", "update-index", "--chmod=+x", "mvnw"));
        for (List<String> command : commands) {
            try {
                Process process = new ProcessBuilder(command)
                        .directory(target.toFile())
                        .redirectErrorStream(true)
                        .start();
                String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                if (process.waitFor() != 0) {
                    System.out.println("  Aviso: '" + String.join(" ", command) + "' falló: " + output.strip());
                    return;
                }
            } catch (IOException e) {
                System.out.println("  Aviso: no se encontró git; inicializa el repositorio a mano (git init).");
                return;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        System.out.println("  Repositorio git creado (rama main), con los archivos preparados para el primer commit");
    }
}
