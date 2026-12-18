package com.example.app.shared.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/**
 * Capa: config. Activa @PreAuthorize: cada puerta de entrada declara quién puede pasar (ADR 0016).
 *
 *   - Lo que entra por HTTP: el @PreAuthorize va en el método del controller, junto a su ruta.
 *   - Lo que no entra por HTTP: el método del service al que llama una tarea o un listener, o que
 *     usan otras funcionalidades (su api) o Spring Security (un puerto de shared.security).
 *
 * ArchitectureTest hace fallar el build si una de esas puertas no lo dice: olvidar un permiso no
 * deja una operación abierta. Las reglas que dependen del recurso ("un CUSTOMER solo ve sus
 * órdenes") están en el service, que es quien tiene el recurso cargado.
 *
 * Las tres formas que se usan:
 *   hasRole('ADMIN')                  solo ADMIN
 *   hasAnyRole('ADMIN', 'CUSTOMER')   ADMIN o CUSTOMER
 *   isAuthenticated()                 cualquiera con token válido, aunque no tenga roles
 *
 * Va aparte de SecurityConfig porque son dos cosas distintas: SecurityConfig decide si la petición
 * entra (el token) y esta clase activa los permisos de cada operación.
 */
@Configuration
@EnableMethodSecurity
public class MethodSecurityConfig {}
