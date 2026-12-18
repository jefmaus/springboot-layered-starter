package com.example.app.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Desarrollo (compose.yaml) y tests (Testcontainers) usan la misma imagen de PostgreSQL. Si alguien
 * sube la versión en un sitio y no en el otro, este test falla.
 */
class ComposeImageTest {

    private static final Pattern IMAGE_LINE = Pattern.compile("(?m)^\\s*image:\\s*(postgres:\\S+)\\s*$");

    @Test
    @DisplayName("compose.yaml usa la misma imagen de PostgreSQL que los tests")
    void sameImageInComposeAndTests() throws IOException {
        Matcher image = IMAGE_LINE.matcher(Files.readString(Path.of("compose.yaml")));

        assertThat(image.find())
                .as("compose.yaml tiene una línea image: postgres:...")
                .isTrue();
        assertThat(image.group(1)).isEqualTo(PostgresTestcontainer.IMAGE);
    }
}
