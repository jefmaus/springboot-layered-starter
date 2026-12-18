-- Catálogo de productos. Las órdenes copian el nombre y el precio de aquí al crearse
-- (order_items.product_id guarda el id del producto), así que cambiar un precio no altera
-- las órdenes que ya existen. Un producto no se borra: se desactiva (active = false).

create table products (
    id         uuid                        not null,
    sku        varchar(50)                 not null,
    name       varchar(200)                not null,
    price      numeric(19, 2)              not null,
    active     boolean                     not null,
    created_at timestamp(6) with time zone not null,
    created_by varchar(64)                 not null,
    updated_by varchar(64)                 not null,
    updated_at timestamp(6) with time zone not null,
    version    bigint                      not null,
    constraint pk_products primary key (id),
    -- El SKU identifica el producto en otros sistemas. JpaProductRepository traduce su violación a
    -- DuplicateSkuException (409). También es el índice de la búsqueda por SKU y del orden ?sort=sku.
    constraint uk_products_sku unique (sku)
);

-- Un índice por cada campo ordenable o filtrable de GET /api/products
-- (JpaProductRepository.SORTABLE_FIELDS y ProductSummaryFilter). El filtro habitual
-- (?active=true) con el orden por defecto (name) usa el índice compuesto.
create index ix_products_name on products (name);
create index ix_products_price on products (price);
create index ix_products_created_at on products (created_at);
create index ix_products_active_name on products (active, name);
