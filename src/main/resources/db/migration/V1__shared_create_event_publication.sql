-- Registro de publicación de eventos de Spring Modulith (ADR 0007): la "bandeja de salida".
--
-- OrderService publica un evento (OrderConfirmed...) dentro de su transacción y Modulith guarda
-- aquí una fila por cada listener que lo debe recibir, en esa MISMA transacción: si la orden se
-- guarda, el evento también; si hay rollback, tampoco queda el evento. Después del commit, el
-- listener se ejecuta en otro hilo y, si termina bien, su fila se borra
-- (spring.modulith.events.completion-mode: delete). Si falla, queda con status = 'FAILED' y
-- FailedEventResubmissionJob la reintenta.
--
-- Es el esquema v2 de spring-modulith-events-jdbc 2.1 (schemas/v2/schema-postgresql.sql) con los
-- nombres de restricción de esta plantilla. Si una versión nueva de Modulith cambia el esquema,
-- se escribe una migración nueva; Modulith no crea la tabla
-- (spring.modulith.events.jdbc.schema-initialization.enabled: false, su valor por defecto).

create table event_publication (
    id                     uuid                     not null,
    listener_id            text                     not null,
    event_type             text                     not null,
    serialized_event       text                     not null,
    publication_date       timestamp with time zone not null,
    completion_date        timestamp with time zone,
    status                 text,
    completion_attempts    integer,
    last_resubmission_date timestamp with time zone,
    constraint pk_event_publication primary key (id)
);

create index ix_event_publication_serialized_event_hash on event_publication using hash (serialized_event);
create index ix_event_publication_completion_date on event_publication (completion_date);
