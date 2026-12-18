-- Usuarios y roles del login propio (ADR 0010). La aplicación comprueba el usuario y la
-- contraseña, y firma sus propios JWT: el "sub" del token es el nombre de usuario.

-- Los roles que existen. Los decide el enum Role (los permisos del código dependen de él), y esta
-- tabla los deja visibles en la base y le pone una clave foránea a user_roles. No son datos de
-- prueba: la aplicación los necesita siempre, por eso van en la migración y no en un cargador.
create table roles (
    code        varchar(20)  not null,
    description varchar(200) not null,
    constraint pk_roles primary key (code)
);

insert into roles (code, description) values
    ('ADMIN', 'Administra la aplicación: puede ejecutar todas las operaciones'),
    ('CUSTOMER', 'Cliente: crea sus órdenes y solo ve y cancela las suyas'),
    ('CONSULTANT', 'Consultor: ve y lista todas las órdenes, sin modificar ninguna');

create table users (
    id            uuid                        not null,
    username      varchar(100)                not null,
    -- El hash BCrypt de la contraseña, nunca la contraseña.
    password_hash varchar(100)                not null,
    email         varchar(320),
    enabled       boolean                     not null,
    created_at    timestamp(6) with time zone not null,
    created_by    varchar(64)                 not null,
    updated_by    varchar(64)                 not null,
    updated_at    timestamp(6) with time zone not null,
    version       bigint                      not null,
    constraint pk_users primary key (id),
    -- Un usuario por nombre. También es el índice del login y de la búsqueda que se hace en cada
    -- petición (por el "sub" del token).
    constraint uk_users_username unique (username)
);

-- Una fila por rol del usuario. La clave primaria impide repetir un rol, y la foránea a roles,
-- usar uno que no existe.
create table user_roles (
    user_id uuid        not null,
    role    varchar(20) not null,
    constraint pk_user_roles primary key (user_id, role),
    constraint fk_user_roles_user foreign key (user_id) references users (id),
    constraint fk_user_roles_role foreign key (role) references roles (code)
);

-- Campos ordenables y filtrables del listado (GET /api/users). username ya tiene el índice de su
-- unique.
create index ix_users_created_at on users (created_at);
create index ix_users_email on users (email);
create index ix_user_roles_role on user_roles (role);
