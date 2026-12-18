package com.example.app.users.service;

import com.example.app.shared.model.Role;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.security.CurrentUser;
import com.example.app.shared.security.SecurityEvents;
import com.example.app.users.dto.CreateUserRequest;
import com.example.app.users.dto.ReplaceRolesRequest;
import com.example.app.users.dto.UserResponse;
import com.example.app.users.exception.UserNotFoundException;
import com.example.app.users.mapper.UserMapper;
import com.example.app.users.model.User;
import com.example.app.users.model.UserId;
import com.example.app.users.repository.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Capa: service. Consultar y administrar usuarios: el propio perfil para cualquiera, todo lo demás
 * (dar de alta, roles, deshabilitar) solo para ADMIN.
 *
 * Las contraseñas se guardan como hash (PasswordEncoder, BCrypt), nunca en claro.
 *
 * Los cambios (altas, roles, deshabilitar, habilitar) se registran en SecurityEvents, que los
 * escribe después del commit: el registro no puede decir que un rol cambió si al final no se guardó.
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final CurrentUser currentUser;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, CurrentUser currentUser, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.currentUser = currentUser;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Da de alta a un usuario con su contraseña y sus roles.
     *
     * El formato de la contraseña (de 8 a 72 caracteres) lo valida el controller con
     * CreateUserRequest; quien llame a este método sin pasar por el controller (los usuarios
     * de prueba de TestUsersLoader) no tiene esa restricción.
     *
     * Lanza InvalidRequestException si un rol no existe
     * Lanza DuplicateUsernameException si ya hay un usuario con ese nombre (409)
     */
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        Set<Role> roles = UserMapper.toRoles(request.roles());
        String passwordHash = passwordEncoder.encode(request.password());
        User user = User.create(
                request.username(),
                passwordHash,
                request.email(),
                roles,
                Instant.now().truncatedTo(ChronoUnit.MICROS));
        userRepository.save(user);
        SecurityEvents.userCreated(user.id().value(), user.username(), user.roles());
        return UserMapper.toResponse(user);
    }

    /** El usuario de la petición. Basta un token válido: también lo puede ver quien aún no tiene roles. */
    @Transactional(readOnly = true)
    public UserResponse getMe() {
        return UserMapper.toResponse(load(currentUser.get().id()));
    }

    /** Lanza UserNotFoundException si no existe */
    @Transactional(readOnly = true)
    public UserResponse getUser(UUID id) {
        return UserMapper.toResponse(load(id));
    }

    /**
     * role: filtro por rol (null = todos)
     * Lanza InvalidRequestException si el rol o el campo de orden no son válidos
     */
    @Transactional(readOnly = true)
    public PageResult<UserResponse> findUsers(String role, PageQuery page) {
        return userRepository
                .findSummaries(UserMapper.toSummaryFilter(role), page)
                .map(UserMapper::toResponse);
    }

    /**
     * Reemplaza todos los roles del usuario.
     *
     * Lanza InvalidRequestException si un rol no existe
     * Lanza UserNotFoundException si no existe
     * Lanza BusinessException si el ADMIN intenta quitarse su propio rol ADMIN
     */
    @Transactional
    public UserResponse replaceRoles(UUID id, ReplaceRolesRequest request) {
        Set<Role> roles = UserMapper.toRoles(request.roles());
        User user = load(id);
        Set<Role> before = user.roles();
        user.replaceRoles(roles, actor());
        userRepository.save(user);
        if (!before.equals(user.roles())) {
            SecurityEvents.rolesChanged(id, before, user.roles());
        }
        return UserMapper.toResponse(user);
    }

    /**
     * Le quita el acceso: ya no puede iniciar sesión, y desde la siguiente petición su token responde 401.
     *
     * Lanza UserNotFoundException si no existe
     * Lanza BusinessException si el ADMIN intenta deshabilitarse a sí mismo
     */
    @Transactional
    public UserResponse disable(UUID id) {
        User user = load(id);
        user.disable(actor());
        userRepository.save(user);
        SecurityEvents.userDisabled(id);
        return UserMapper.toResponse(user);
    }

    /** Lanza UserNotFoundException si no existe */
    @Transactional
    public UserResponse enable(UUID id) {
        User user = load(id);
        user.enable();
        userRepository.save(user);
        SecurityEvents.userEnabled(id);
        return UserMapper.toResponse(user);
    }

    private UserId actor() {
        return new UserId(currentUser.get().id());
    }

    private User load(UUID id) {
        return userRepository.findById(new UserId(id)).orElseThrow(() -> new UserNotFoundException(id));
    }
}
