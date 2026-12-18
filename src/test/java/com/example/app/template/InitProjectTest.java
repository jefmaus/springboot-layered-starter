package com.example.app.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * scripts/InitProject.java: genera un proyecto de verdad en una carpeta temporal y comprueba
 * que no queda rastro de la plantilla. Si alguien agrega un archivo con el nombre o el paquete
 * escritos de una forma que el script no cambia, este test lo dice.
 *
 * Solo existe en la plantilla: el script no copia este paquete al proyecto nuevo. Que el proyecto
 * generado compile y pase sus tests se comprobó al crear el script; no se repite en cada build
 * porque tardaría tanto como el build entero.
 */
class InitProjectTest {

    private static Process run(Path target, String... options) throws IOException {
        // La salida en UTF-8 aunque la consola de Windows use otra codificación
        List<String> command = new ArrayList<>(List.of(
                ProcessHandle.current().info().command().orElse("java"),
                "-Dstdout.encoding=UTF-8",
                "-Dstderr.encoding=UTF-8",
                "scripts/InitProject.java"));
        command.addAll(List.of(options));
        if (target != null) {
            command.addAll(List.of("--target", target.toString()));
        }
        return new ProcessBuilder(command).redirectErrorStream(true).start();
    }

    private static String output(Process process) throws Exception {
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        process.waitFor();
        return output;
    }

    private static boolean isText(Path file) throws IOException {
        try {
            StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(Files.readAllBytes(file)));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }

    @Test
    @DisplayName("Genera el proyecto con su nombre, paquete y groupId, sin rastro de la plantilla")
    void generatesProject(@TempDir Path temp) throws Exception {
        Path target = temp.resolve("billing-service");

        Process process = run(target, "--name", "billing-service", "--package", "com.acme.billing", "--no-git");
        String output = output(process);

        assertThat(process.exitValue()).as(output).isZero();
        assertThat(target.resolve("src/main/java/com/acme/billing/Application.java"))
                .exists();
        assertThat(target.resolve("src/test/java/com/acme/billing/architecture/ArchitectureTest.java"))
                .content()
                .contains("ROOT = \"com.acme.billing\"");
        assertThat(target.resolve("src/main/java/com/example")).doesNotExist();
        assertThat(target.resolve("scripts/InitProject.java"))
                .as("el script es de la plantilla")
                .doesNotExist();
        assertThat(target.resolve("src/test/java/com/acme/billing/template")).doesNotExist();
        assertThat(target.resolve("docs/presentacion")).doesNotExist();
        assertThat(target.resolve("docs/adr/0009-crear-proyectos-desde-la-plantilla.md"))
                .doesNotExist();
        assertThat(target.resolve("target")).doesNotExist();
        assertThat(target.resolve(".git")).doesNotExist();
        assertThat(target.resolve(".claude/skills/new-feature/SKILL.md"))
                .content()
                .contains("com.acme.billing");

        assertThat(target.resolve("pom.xml"))
                .content()
                .contains("<groupId>com.acme</groupId>", "<artifactId>billing-service</artifactId>")
                .contains("com/acme/billing/Application.class");
        assertThat(target.resolve("src/main/resources/application.yml"))
                .content()
                .contains("name: billing-service");
        assertThat(target.resolve("README.md"))
                .content()
                .startsWith("# billing-service")
                .contains("Backend **Spring Boot**")
                .doesNotContain("Crear un proyecto nuevo", "Plantilla base");
        assertThat(target.resolve("CLAUDE.md")).content().doesNotContain("Hoja de ruta de la plantilla", "InitProject");

        List<String> leftovers = new ArrayList<>();
        try (Stream<Path> files = Files.walk(target)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                if (!isText(file)) {
                    continue;
                }
                String text = Files.readString(file);
                for (String trace : List.of(
                        "com.example.app",
                        "com/example/app",
                        "springboot-layered-starter",
                        "plantilla:inicio",
                        "plantilla:fin",
                        "<!-- proyecto:")) {
                    if (text.contains(trace)) {
                        leftovers.add(target.relativize(file) + " → " + trace);
                    }
                }
            }
        }
        assertThat(leftovers)
                .as("restos de la plantilla en el proyecto generado")
                .isEmpty();
    }

    @Test
    @DisplayName("Rechaza un nombre o un paquete inválidos y una carpeta de destino con contenido")
    void rejectsInvalidInput(@TempDir Path temp) throws Exception {
        Process badName = run(temp.resolve("a"), "--name", "Billing Service", "--package", "com.acme.billing");
        assertThat(output(badName)).contains("--name debe ir en minúsculas");
        assertThat(badName.exitValue()).isEqualTo(2);

        Process badPackage = run(temp.resolve("b"), "--name", "billing", "--package", "com.acme.class");
        assertThat(output(badPackage)).contains("palabra reservada 'class'");

        Process missing = run(temp.resolve("c"), "--name", "billing");
        assertThat(output(missing)).contains("falta --package");

        Files.writeString(temp.resolve("ocupado.txt"), "algo");
        Process notEmpty = run(temp, "--name", "billing", "--package", "com.acme.billing");
        assertThat(output(notEmpty)).contains("ya existe y no está vacía");
        assertThat(notEmpty.exitValue()).isEqualTo(2);
    }
}
