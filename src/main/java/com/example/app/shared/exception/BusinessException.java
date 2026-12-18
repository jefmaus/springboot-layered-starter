package com.example.app.shared.exception;

/**
 * Capa: exception (Java puro).
 *
 * Se lanza cuando se rompe una regla de negocio: una cantidad en cero, una orden sin líneas,
 * dinero negativo... La lanza el model, que no sabe nada de HTTP. Es
 * shared.web.GlobalExceptionHandler quien decide que esto es un
 * 422 Unprocessable Content.
 *
 * Se usa tal cual (new BusinessException("...")) para reglas simples, o se hereda
 * cuando la respuesta necesita un título propio o campos extra.
 */
public class BusinessException extends ApplicationException {

    public BusinessException(String message) {
        super(message);
    }

    @Override
    public String title() {
        return "Regla de negocio violada";
    }
}
