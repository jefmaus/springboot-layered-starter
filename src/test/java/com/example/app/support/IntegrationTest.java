package com.example.app.support;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * Un test de integración: la aplicación completa, con PostgreSQL (PostgresTestcontainer),
 * los tokens de prueba (TestJwt) y MockMvc.
 *
 * Todos los tests que la usan comparten la misma configuración, así que Spring arranca la
 * aplicación una sola vez para todos (salvo los que añaden un @MockitoBean o un perfil).
 *
 * Sin perfil: es la configuración de producción, sin datos de ejemplo ni usuarios de prueba.
 * TestUsers da de alta a los usuarios de cada test (TestJwt.ADMIN con el rol ADMIN). Las tareas
 * programadas están apagadas (un test no puede depender de cuándo corren): el test llama al
 * service directamente, con RunAs.system.
 * Los eventos sí se entregan, en otro hilo y después del commit: para comprobar su efecto, espera
 * con verify(..., timeout(5_000)) o Awaitility.
 *
 * TestProducts crea productos, porque toda orden necesita alguno del catálogo.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@SpringBootTest(
        properties = {
            // Las tareas programadas no corren solas en los tests: cada test las llama cuando las necesita
            "app.orders.expiration.enabled=false",
            "app.events.resubmission.enabled=false"
        })
@AutoConfigureMockMvc
@Import({PostgresTestcontainer.class, TestJwt.class, TestUsers.class, TestProducts.class})
public @interface IntegrationTest {}
