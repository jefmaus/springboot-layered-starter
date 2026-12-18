-- ─────────────────────────────────────────────────────────────────────────────
--  orders: tablas de la funcionalidad de referencia.
--
--  Reglas de las migraciones (ADR 0005):
--   - Nombre: V<n>__<funcionalidad>_<qué>.sql, con n secuencial.
--   - Una migración aplicada NUNCA se edita: Flyway guarda su checksum y falla si
--     cambia. Cada cambio de esquema es una migración nueva.
--   - Hibernate no crea tablas (ddl-auto: validate): solo comprueba que las
--     entities coinciden con lo que se crea aquí.
--   - Las reglas de negocio (cantidad > 0, estados válidos) viven en el model, no
--     en CHECKs. Aquí solo va la forma de los datos: tipos, NOT NULL, claves e índices.
--   - El id de otra funcionalidad se guarda como uuid y sin clave foránea: cada
--     funcionalidad es dueña de sus tablas.
-- ─────────────────────────────────────────────────────────────────────────────

create table orders (
    id           uuid                        not null,
    -- El usuario dueño de la orden (users.id).
    customer_id  uuid                        not null,
    status       varchar(20)                 not null,
    -- Copia de Order.total() para el camino de solo lectura (ADR 0002). La escribe
    -- OrderEntityMapper en cada save; al leer, el total lo calcula el model.
    total_amount numeric(19, 2)              not null,
    created_at   timestamp(6) with time zone not null,
    -- Auditoría (shared.entity.AuditedEntity): quién la creó, y quién y cuándo la cambió por
    -- última vez.
    created_by   varchar(64)                 not null,
    updated_by   varchar(64)                 not null,
    updated_at   timestamp(6) with time zone not null,
    -- Bloqueo optimista (@Version)
    version      bigint                      not null,
    constraint pk_orders primary key (id)
);

-- Líneas de la orden (@ElementCollection). La PK empieza por order_id, así que también
-- sirve para cargar las líneas de una orden y para el size(o.items) del listado.
create table order_items (
    order_id     uuid           not null,
    line_number  integer        not null,
    -- El producto (products.id). Su nombre y su precio se copian al crear la orden: si el
    -- catálogo cambia, la orden no.
    product_id   uuid           not null,
    product_name varchar(255)   not null,
    quantity     integer        not null,
    unit_price   numeric(19, 2) not null,
    constraint pk_order_items primary key (order_id, line_number),
    constraint fk_order_items_order foreign key (order_id) references orders (id),
    constraint ck_order_items_line_number check (line_number >= 0)
);

-- Un índice por cada campo ordenable o filtrable de GET /api/orders
-- (JpaOrderRepository.SORTABLE_FIELDS y OrderSummaryFilter).
create index ix_orders_created_at on orders (created_at);
create index ix_orders_customer_id_created_at on orders (customer_id, created_at);
create index ix_orders_status_created_at on orders (status, created_at);
create index ix_orders_total_amount on orders (total_amount);
