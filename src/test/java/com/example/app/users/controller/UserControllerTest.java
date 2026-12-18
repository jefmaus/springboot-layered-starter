package com.example.app.users.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.model.Role;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.pagination.SortOrder;
import com.example.app.support.ControllerTest;
import com.example.app.support.TestJwt;
import com.example.app.users.dto.CreateUserRequest;
import com.example.app.users.dto.ReplaceRolesRequest;
import com.example.app.users.dto.UserResponse;
import com.example.app.users.exception.UserNotFoundException;
import com.example.app.users.service.UserService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** HTTP ⇄ UserService, con la seguridad HTTP de verdad y el service simulado. Ver OrderControllerTest. */
@ControllerTest(UserController.class)
class UserControllerTest {

    private static final UUID ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final RequestPostProcessor USER = TestJwt.withRoles(Role.ADMIN);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    private static UserResponse ana(boolean enabled, String... roles) {
        return new UserResponse(
                ID.toString(),
                "ana",
                "ana@example.com",
                enabled,
                List.of(roles),
                Instant.parse("2026-01-01T10:00:00Z"));
    }

    @Test
    @DisplayName("GET /api/users/me → 200 con el usuario y sus roles")
    void me() throws Exception {
        given(userService.getMe()).willReturn(ana(true, "CUSTOMER"));

        mockMvc.perform(get("/api/users/me").with(USER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("ana"))
                .andExpect(jsonPath("$.roles[0]").value("CUSTOMER"))
                .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    @DisplayName("GET /api/users con role, page, size y sort → llegan tal cual al service")
    void list() throws Exception {
        given(userService.findUsers(any(), any())).willReturn(PageResult.of(List.of(ana(true)), PageQuery.of(1, 5), 6));

        mockMvc.perform(get("/api/users")
                        .with(USER)
                        .param("role", "CONSULTANT")
                        .param("page", "1")
                        .param("size", "5")
                        .param("sort", "email"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.content[0].id").value(ID.toString()));

        verify(userService).findUsers("CONSULTANT", PageQuery.of(1, 5, SortOrder.asc("email")));
    }

    @Test
    @DisplayName("POST /api/users → 201 con Location; la contraseña llega al service y no sale en la respuesta")
    void createUser() throws Exception {
        given(userService.createUser(
                        new CreateUserRequest("ana", "una-clave-larga", "ana@example.com", List.of("CUSTOMER"))))
                .willReturn(ana(true, "CUSTOMER"));

        mockMvc.perform(post("/api/users")
                        .with(USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "ana", "password": "una-clave-larga",
                                 "email": "ana@example.com", "roles": ["CUSTOMER"]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "http://localhost/api/users/" + ID))
                .andExpect(jsonPath("$.username").value("ana"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("POST /api/users con usuario, contraseña o email inválidos → 400 por campo, sin llamar al service")
    void createUserInvalid() throws Exception {
        mockMvc.perform(post("/api/users")
                        .with(USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\": \"a b\", \"password\": \"corta\", \"email\": \"no\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.password").value("de 8 a 72 caracteres"))
                .andExpect(jsonPath("$.errors.email").value("no es un email válido"))
                .andExpect(jsonPath("$.errors.roles").exists());

        verifyNoInteractions(userService);
    }

    @Test
    @DisplayName("PUT /api/users/{id}/roles → 200 con los roles nuevos")
    void replaceRoles() throws Exception {
        given(userService.replaceRoles(ID, new ReplaceRolesRequest(List.of("ADMIN", "CUSTOMER"))))
                .willReturn(ana(true, "ADMIN", "CUSTOMER"));

        mockMvc.perform(put("/api/users/{id}/roles", ID)
                        .with(USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"roles\": [\"ADMIN\", \"CUSTOMER\"] }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(2));
    }

    @Test
    @DisplayName("PUT roles sin la lista o con un rol en blanco → 400 por campo, sin llamar al service")
    void replaceRolesInvalid() throws Exception {
        mockMvc.perform(put("/api/users/{id}/roles", ID)
                        .with(USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.roles").value("es obligatorio"));
        mockMvc.perform(put("/api/users/{id}/roles", ID)
                        .with(USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"roles\": [\" \"] }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['errors']['roles[0]']").exists());

        verifyNoInteractions(userService);
    }

    @Test
    @DisplayName("disable / enable → 200 con el estado nuevo")
    void disableAndEnable() throws Exception {
        given(userService.disable(ID)).willReturn(ana(false));
        given(userService.enable(ID)).willReturn(ana(true));

        mockMvc.perform(post("/api/users/{id}/disable", ID).with(USER))
                .andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(post("/api/users/{id}/enable", ID).with(USER))
                .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    @DisplayName("UserNotFoundException → 404 con el id; BusinessException → 422; sin permiso → 403")
    void errors() throws Exception {
        given(userService.getUser(ID)).willThrow(new UserNotFoundException(ID));
        given(userService.disable(ID)).willThrow(new BusinessException("No puedes deshabilitarte a ti mismo"));

        mockMvc.perform(get("/api/users/{id}", ID).with(USER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Usuario no encontrado"))
                .andExpect(jsonPath("$.userId").value(ID.toString()));
        mockMvc.perform(post("/api/users/{id}/disable", ID).with(USER))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("No puedes deshabilitarte a ti mismo"));
        mockMvc.perform(post("/api/users/{id}/enable", ID).with(TestJwt.withRoles(Role.CUSTOMER, Role.CONSULTANT)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Sin token → 401")
    void withoutToken() throws Exception {
        mockMvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());

        verifyNoInteractions(userService);
    }
}
