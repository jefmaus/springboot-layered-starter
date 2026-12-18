package com.example.app.users.controller;

import com.example.app.users.dto.LoginRequest;
import com.example.app.users.dto.TokenResponse;
import com.example.app.users.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Capa: controller. El login.
 *
 *   POST /api/auth/login   {"username": "admin", "password": "admin"}
 *     200 → {"accessToken": "eyJ...", "tokenType": "Bearer", "expiresIn": 43200}
 *     401 → usuario o contraseña incorrectos, o usuario deshabilitado
 *
 * expiresIn son los segundos que vale el token (app.security.jwt.ttl; por defecto, 12 horas). El
 * accessToken se envía después en cada petición, en la cabecera Authorization: Bearer eyJ...
 * Es la única ruta del API que no pide token (SecurityConfig).
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @PreAuthorize("permitAll()")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }
}
