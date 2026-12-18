package com.example.app.notifications.client.http;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/**
 * Capa: client.http. El API HTTP del proveedor de email, como interfaz declarativa
 * (@HttpExchange): Spring genera la implementación sobre un RestClient.
 *
 * Es el "send API" de Mailpit (https://mailpit.axllent.org/docs/api-v1/), el servidor
 * de correo de desarrollo de compose.yaml. Para un proveedor real (Amazon SES, SendGrid,
 * Postmark...) se cambian esta interfaz y sus records, y HttpEmailClient si su forma de
 * autenticarse lo pide. Nada fuera de client.http se entera.
 */
@HttpExchange(url = "/api/v1", contentType = "application/json", accept = "application/json")
public interface EmailApi {

    @PostExchange("/send")
    SendResponse send(@RequestBody SendRequest request);

    /** El cuerpo de la petición, con los nombres de campo que exige el proveedor. */
    record SendRequest(
            @JsonProperty("From") Address from,
            @JsonProperty("To") List<Address> to,
            @JsonProperty("Subject") String subject,
            @JsonProperty("Text") String text) {}

    record Address(
            @JsonProperty("Email") String email,
            @JsonProperty("Name") String name) {}

    /** El proveedor devuelve el id que asignó al mensaje. */
    record SendResponse(@JsonProperty("ID") String id) {}
}
