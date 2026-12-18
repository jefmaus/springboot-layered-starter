package com.example.app.users.service;

import com.example.app.users.api.UserContact;
import com.example.app.users.api.UserDirectory;
import com.example.app.users.model.UserId;
import com.example.app.users.repository.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Capa: service. Implementa la API pública UserDirectory.
 *
 * Solo ADMIN: el email es un dato personal y quien lo necesita es un proceso interno (un
 * listener que se ejecuta como RunAs.system), no un cliente del API.
 */
@Service
public class UserDirectoryService implements UserDirectory {

    private final UserRepository userRepository;

    public UserDirectoryService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public Optional<UserContact> findContact(UUID userId) {
        return userRepository
                .findById(new UserId(userId))
                .filter(user -> user.email() != null)
                .map(user -> new UserContact(user.id().value(), user.email()));
    }
}
