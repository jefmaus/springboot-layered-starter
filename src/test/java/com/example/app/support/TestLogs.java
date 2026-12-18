package com.example.app.support;

import com.jayway.jsonpath.JsonPath;
import java.util.stream.Collectors;
import org.springframework.boot.test.system.CapturedOutput;

/**
 * Los mensajes de log que capturó un test. Los tests usan la configuración de producción, así que
 * el log es JSON (ECS), una línea por evento, y las comillas de un mensaje salen escapadas
 * (\"). Para comprobar un mensaje, se lee su campo message.
 */
public final class TestLogs {

    private TestLogs() {}

    /** Los mensajes de todas las líneas JSON capturadas, uno por línea. */
    public static String messages(CapturedOutput output) {
        return output.getAll()
                .lines()
                .filter(line -> line.startsWith("{") && line.contains("\"message\""))
                .map(line -> JsonPath.<String>read(line, "$.message"))
                .collect(Collectors.joining("\n"));
    }
}
