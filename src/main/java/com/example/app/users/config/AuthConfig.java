package com.example.app.users.config;

import com.example.app.shared.config.SecurityProperties;
import com.example.app.users.service.UserAccountService;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Capa: config. Todo lo del login: cómo se guardan las contraseñas, cómo se comprueban y cómo se
 * firma el token. Validar el token en cada petición es cosa de SecurityConfig.
 */
@Configuration(proxyBeanMethods = false)
public class AuthConfig {

    /** Guarda las contraseñas como hash BCrypt, nunca en claro. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /** Firma los tokens del login (AuthService) con la misma clave con que SecurityConfig los valida. */
    @Bean
    public JwtEncoder jwtEncoder(SecurityProperties properties) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(properties.jwt().signingKey()));
    }

    /**
     * Comprueba usuario y contraseña en el login. El estado de la cuenta (deshabilitada) se revisa
     * después de la contraseña: así solo quien conoce la contraseña sabe que la cuenta existe.
     */
    @Bean
    public AuthenticationManager authenticationManager(UserAccountService users, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(passwordEncoder);
        provider.setPreAuthenticationChecks(user -> {});
        provider.setPostAuthenticationChecks(new AccountStatusUserDetailsChecker());
        return new ProviderManager(provider);
    }
}
