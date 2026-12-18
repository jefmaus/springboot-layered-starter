package com.example.app.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * La base de datos de los tests: un PostgreSQL real en un contenedor (Testcontainers), el mismo
 * motor y la misma versión que en desarrollo y producción. Cada test que toca la base de datos lo
 * importa con @Import(PostgresTestcontainer.class).
 *
 * Hay un solo contenedor para toda la ejecución: el campo es static y todos los
 * contextos de Spring reciben la misma instancia (start() no hace nada si ya está
 * arrancado). Levantar uno por contexto multiplicaría el tiempo del build. Por eso su
 * stop() no hace nada: Spring para los contenedores que son beans al cerrar cada
 * contexto, y el primero en cerrarse se lo quitaría a los demás (que, al apagarse, todavía
 * consultan event_publication). Testcontainers (Ryuk) lo borra al terminar la JVM.
 *
 * Como la base es compartida, cada test se aísla así:
 *   - Repository (@DataJpaTest): un @Sql vacía las tablas dentro de la
 *     transacción del test, que se revierte al final. Ve las tablas vacías sin borrar nada de
 *     los demás tests.
 *   - Integración (@SpringBootTest): crea sus propios datos y filtra por ellos
 *     (un customerId único). Nunca cuenta la tabla entera.
 *
 * Con @ServiceConnection, Spring toma la URL, el usuario y la contraseña del contenedor: no hace
 * falta ninguna propiedad ni un perfil test. Flyway crea el esquema igual que en producción.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestcontainer {

    /** La misma imagen que compose.yaml: ComposeImageTest lo comprueba. */
    public static final String IMAGE = "postgres:19-alpine";

    private static final PostgreSQLContainer POSTGRES = new SharedPostgreSQLContainer();

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return POSTGRES;
    }

    /** El contenedor compartido: ningún contexto lo para; lo borra Ryuk al terminar la JVM. */
    private static final class SharedPostgreSQLContainer extends PostgreSQLContainer {

        SharedPostgreSQLContainer() {
            super(IMAGE);
        }

        @Override
        public void stop() {
            // a propósito: lo comparten todos los contextos de la ejecución
        }
    }
}
