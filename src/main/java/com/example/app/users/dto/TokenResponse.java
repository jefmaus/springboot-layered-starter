package com.example.app.users.dto;

/**
 * Capa: dto. La respuesta del login, con los nombres del estándar OAuth2 (RFC 6749): el token se
 * envía después en Authorization: <tokenType> <accessToken>.
 *
 * accessToken: el JWT
 * tokenType: siempre Bearer
 * expiresIn: cuántos segundos vale
 */
public record TokenResponse(String accessToken, String tokenType, long expiresIn) {

    /** Sin el token: un toString() puede acabar en un log. */
    @Override
    public String toString() {
        return "TokenResponse[tokenType=" + tokenType + ", expiresIn=" + expiresIn + "]";
    }
}
