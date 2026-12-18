package com.example.app.shared.web;

import com.example.app.shared.exception.ApplicationException;
import com.example.app.shared.exception.BusinessException;
import com.example.app.shared.exception.ConflictException;
import com.example.app.shared.exception.ExternalServiceException;
import com.example.app.shared.exception.ForbiddenException;
import com.example.app.shared.exception.InvalidRequestException;
import com.example.app.shared.exception.NotFoundException;
import com.example.app.shared.security.SecurityEvents;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Capa: shared.web. El único sitio que convierte excepciones en respuestas HTTP, para todas las
 * funcionalidades.
 *
 * No conoce ninguna funcionalidad. Trabaja con las clases base de
 * shared.exception; cada funcionalidad hereda de ellas y aporta su título, su detalle y
 * sus campos extra (ApplicationException.title(), ApplicationException.detail(),
 * ApplicationException.properties()). Una funcionalidad nueva no toca esta clase.
 *
 * Qué responde a cada caso, y quién lo lanza:
 *   400  Falta un campo del JSON o no es válido (Bean Validation, antes de entrar al controller).
 *   400  Un parámetro no tiene el formato esperado, como un id que no es UUID (Spring MVC).
 *   400  InvalidRequestException: paginación, orden o filtro inválidos (shared.web, el mapper o
 *        el repository).
 *   401  AuthenticationException: login fallido, sin token, token inválido o usuario
 *        deshabilitado (el login o la cadena de filtros de seguridad).
 *   403  AccessDeniedException: el rol no permite la operación (un @PreAuthorize).
 *   403  ForbiddenException: la operación sí, pero no sobre este recurso (el service).
 *   404  NotFoundException, como OrderNotFoundException (el service).
 *   409  ConflictException, como InvalidOrderStateException o ConcurrentUpdateException (el model,
 *        o el repository por el bloqueo optimista).
 *   422  BusinessException: se rompe una regla de negocio (el model).
 *   502  ExternalServiceException: otro sistema falló o no respondió (un client, tras los
 *        reintentos).
 *   500  Cualquier otra: algo que nadie esperaba.
 *
 * Todas las respuestas usan ProblemDetail (RFC 9457).
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(InvalidRequestException.class)
    public ProblemDetail handleInvalidRequest(InvalidRequestException ex) {
        return fromApplicationException(HttpStatus.BAD_REQUEST, ex);
    }

    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail handleNotFound(NotFoundException ex) {
        return fromApplicationException(HttpStatus.NOT_FOUND, ex);
    }

    /**
     * Choque con el estado actual: un cambio de estado no permitido, o dos peticiones que
     * cambiaron el mismo recurso a la vez (bloqueo optimista con @Version). En el segundo
     * caso la transacción ya hizo rollback; el cliente puede volver a consultar y reintentar.
     */
    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex) {
        return fromApplicationException(HttpStatus.CONFLICT, ex);
    }

    @ExceptionHandler(BusinessException.class)
    public ProblemDetail handleBusinessRule(BusinessException ex) {
        return fromApplicationException(HttpStatus.UNPROCESSABLE_CONTENT, ex);
    }

    /** Otro sistema falló: se registra con su causa (el detalle técnico va al log, no al cliente). */
    @ExceptionHandler(ExternalServiceException.class)
    public ProblemDetail handleExternalService(ExternalServiceException ex) {
        log.error("{}: {}", ex.title(), ex.getMessage(), ex);
        ProblemDetail problem = problem(HttpStatus.BAD_GATEWAY, ex.title(), ex.detail());
        ex.properties().forEach(problem::setProperty);
        return problem;
    }

    /**
     * 401: el usuario o la contraseña del login no son correctos, o no hay token, o no es válido
     * (firma, caducidad, emisor), o el usuario está deshabilitado. La del token la lanza la cadena de
     * filtros de seguridad, antes de llegar a cualquier controller (SecurityConfig la trae
     * hasta aquí y ya puso la cabecera WWW-Authenticate: Bearer ...); la del login, el
     * AuthenticationManager del login.
     *
     * El detalle no repite el motivo técnico (eso va al log). Un login fallido no dice si lo que
     * falló fue el usuario o la contraseña: así no sirve para averiguar qué usuarios existen.
     */
    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        if (!(ex instanceof InsufficientAuthenticationException)) {
            // Sin token es lo normal en una ruta protegida; un token rechazado sí merece un registro.
            SecurityEvents.authenticationFailed(request.getMethod(), request.getRequestURI(), ex.getMessage());
        }
        String detail;
        if (ex instanceof DisabledException) {
            detail = "El usuario está deshabilitado";
        } else if (ex instanceof BadCredentialsException) {
            detail = "Usuario o contraseña incorrectos";
        } else {
            detail = "Falta el token de acceso o no es válido";
        }
        return problem(HttpStatus.UNAUTHORIZED, "No autenticado", detail);
    }

    /**
     * 403: el usuario está autenticado, pero su rol no le permite la operación. La lanza un
     * @PreAuthorize, en el controller o en el service. Sin este método, el de Exception la convertiría en un 500.
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        SecurityEvents.accessDenied(request.getMethod(), request.getRequestURI(), ex.getMessage());
        return problem(HttpStatus.FORBIDDEN, "Acceso denegado", "No tienes permiso para esta operación");
    }

    /** 403: su rol le permite la operación, pero no sobre este recurso (lo decide el service). */
    @ExceptionHandler(ForbiddenException.class)
    public ProblemDetail handleForbidden(ForbiddenException ex, HttpServletRequest request) {
        SecurityEvents.accessDenied(request.getMethod(), request.getRequestURI(), ex.getMessage());
        return fromApplicationException(HttpStatus.FORBIDDEN, ex);
    }

    /** Red de seguridad: se registra la traza completa y al cliente le llega un mensaje genérico. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Error inesperado", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno", "Ocurrió un error inesperado");
    }

    /** Falta algún campo del JSON: se devuelve cada campo con su error. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult()
                .getFieldErrors()
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));

        log.warn("Petición inválida: {}", errors);
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Petición inválida", "Uno o más campos no son válidos");
        problem.setProperty("errors", errors);
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /** El cuerpo no se puede leer: JSON roto, o un texto donde va un número. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        log.warn("Cuerpo ilegible: {}", ex.getMostSpecificCause().getMessage());
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Petición inválida", "El cuerpo no es un JSON válido");
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /** Un parámetro de la URL que no es del tipo esperado: /api/orders/abc o ?customerId=abc (no son UUID). */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String field = ex.getPropertyName() != null ? ex.getPropertyName() : "valor";
        log.warn("Parámetro con formato inválido: {} = {}", field, ex.getValue());
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Petición inválida", "Uno o más campos no son válidos");
        problem.setProperty("errors", Map.of(field, "no es un identificador válido"));
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /** Arma la respuesta con lo que la propia excepción dice de sí misma: título, detalle y campos extra. */
    private static ProblemDetail fromApplicationException(HttpStatus status, ApplicationException ex) {
        log.warn("{}: {}", ex.title(), ex.getMessage());
        ProblemDetail problem = problem(status, ex.title(), ex.detail());
        ex.properties().forEach(problem::setProperty);
        return problem;
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
