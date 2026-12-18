package com.example.app.users.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.example.app.shared.model.Role;
import com.example.app.users.api.UserContact;
import com.example.app.users.model.User;
import com.example.app.users.model.UserId;
import com.example.app.users.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** La API pública de users: solo el contacto, nunca el model ni los roles. */
@ExtendWith(MockitoExtension.class)
class UserDirectoryServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserDirectoryService directory;

    @Test
    @DisplayName("Devuelve el email del usuario; sin email o si no existe, vacío")
    void findContact() {
        User ana = User.create("ana", "{noop}secreto", "ana@example.com", Set.of(Role.CUSTOMER), NOW);
        User noEmail = User.create("luis", "{noop}secreto", null, Set.of(Role.CUSTOMER), NOW);
        UUID unknown = UUID.randomUUID();
        given(userRepository.findById(ana.id())).willReturn(Optional.of(ana));
        given(userRepository.findById(noEmail.id())).willReturn(Optional.of(noEmail));
        given(userRepository.findById(new UserId(unknown))).willReturn(Optional.empty());

        assertThat(directory.findContact(ana.id().value()))
                .contains(new UserContact(ana.id().value(), "ana@example.com"));
        assertThat(directory.findContact(noEmail.id().value())).isEmpty();
        assertThat(directory.findContact(unknown)).isEmpty();
    }
}
