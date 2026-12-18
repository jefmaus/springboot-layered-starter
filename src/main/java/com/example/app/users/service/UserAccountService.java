package com.example.app.users.service;

import com.example.app.shared.model.Role;
import com.example.app.shared.security.UserAccount;
import com.example.app.shared.security.UserAccountProvider;
import com.example.app.users.model.User;
import com.example.app.users.repository.UserRepository;
import java.util.Optional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Capa: service. Los usuarios tal como los necesita la seguridad, en sus dos momentos:
 *
 *   - En el login (UserDetailsService): el AuthenticationManager de users.config.AuthConfig
 *     pide el usuario y el hash de su contraseña para compararla.
 *   - En cada petición (UserAccountProvider): JwtUserAuthenticationConverter
 *     pide el usuario del token, sus roles y si sigue habilitado.
 *
 * Los dos métodos llevan @PreAuthorize porque los llama Spring Security, no un controller
 * (ADR 0016), y es permitAll(): se llaman para autenticar, así que todavía no hay un usuario
 * cuyos permisos mirar.
 */
@Service
public class UserAccountService implements UserAccountProvider, UserDetailsService {

    private final UserRepository userRepository;

    public UserAccountService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public Optional<UserAccount> findByUsername(String username) {
        return userRepository
                .findByUsername(username)
                .map(user -> new UserAccount(user.id().value(), user.username(), user.roles(), user.isEnabled()));
    }

    /**
     * Si el usuario no existe, DaoAuthenticationProvider responde el mismo 401 que con una contraseña
     * incorrecta, y además compara contra un hash falso para tardar lo mismo: el tiempo de respuesta
     * tampoco dice qué usuarios existen.
     */
    @Override
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) {
        User user = userRepository
                .findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("No hay un usuario con ese nombre"));
        return org.springframework.security.core.userdetails.User.withUsername(user.username())
                .password(user.passwordHash())
                .disabled(!user.isEnabled())
                .roles(user.roles().stream().map(Role::name).toArray(String[]::new))
                .build();
    }
}
