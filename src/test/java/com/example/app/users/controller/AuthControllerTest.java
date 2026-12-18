package com.example.app.users.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.support.ControllerTest;
import com.example.app.users.dto.LoginRequest;
import com.example.app.users.dto.TokenResponse;
import com.example.app.users.service.AuthService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** HTTP ⇄ AuthService: el login no pide token, y sus errores son 400 y 401 en ProblemDetail. */
@ControllerTest(AuthController.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    private static final String ANA = "{\"username\": \"ana\", \"password\": \"secreto\"}";

    @Test
    @DisplayName("POST /api/auth/login sin token → 200 con el token")
    void login() throws Exception {
        given(authService.login(new LoginRequest("ana", "secreto")))
                .willReturn(new TokenResponse("eyJ.token", "Bearer", 43200));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ANA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("eyJ.token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(43200));
    }

    @Test
    @DisplayName("Sin usuario o sin contraseña → 400 por campo, sin llamar al service")
    void invalid() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.password").exists());

        verifyNoInteractions(authService);
    }

    @Test
    @DisplayName("Contraseña incorrecta o usuario deshabilitado → 401 con el motivo")
    void unauthorized() throws Exception {
        given(authService.login(new LoginRequest("ana", "secreto")))
                .willThrow(new BadCredentialsException("Bad credentials"))
                .willThrow(new DisabledException("User is disabled"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ANA))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Usuario o contraseña incorrectos"));
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ANA))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("El usuario está deshabilitado"));
    }
}
