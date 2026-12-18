package com.example.app.users.controller;

import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.users.dto.CreateUserRequest;
import com.example.app.users.dto.ReplaceRolesRequest;
import com.example.app.users.dto.UserResponse;
import com.example.app.users.service.UserService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Capa: controller. Usuarios y roles.
 *
 *   GET  /api/users/me             → UserService.getMe          (cualquier usuario autenticado)
 *   POST /api/users                → UserService.createUser     (ADMIN; 201 con Location)
 *   GET  /api/users                → UserService.findUsers      (ADMIN; paginado: page, size, sort, role)
 *   GET  /api/users/{id}           → UserService.getUser        (ADMIN)
 *   PUT  /api/users/{id}/roles     → UserService.replaceRoles   (ADMIN)
 *   POST /api/users/{id}/disable   → UserService.disable        (ADMIN)
 *   POST /api/users/{id}/enable    → UserService.enable         (ADMIN)
 *
 * Los usuarios los da de alta un ADMIN, con su contraseña. Quién puede llamar a cada ruta lo dice
 * su @PreAuthorize (ADR 0016).
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public UserResponse getMe() {
        return userService.getMe();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        UserResponse created = userService.createUser(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PageResult<UserResponse> findUsers(PageQuery page, @RequestParam(required = false) String role) {
        return userService.findUsers(role, page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse getUser(@PathVariable UUID id) {
        return userService.getUser(id);
    }

    @PutMapping("/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse replaceRoles(@PathVariable UUID id, @Valid @RequestBody ReplaceRolesRequest request) {
        return userService.replaceRoles(id, request);
    }

    @PostMapping("/{id}/disable")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse disable(@PathVariable UUID id) {
        return userService.disable(id);
    }

    @PostMapping("/{id}/enable")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse enable(@PathVariable UUID id) {
        return userService.enable(id);
    }
}
