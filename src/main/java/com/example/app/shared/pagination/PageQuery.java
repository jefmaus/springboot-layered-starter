package com.example.app.shared.pagination;

import java.util.List;

/**
 * Capa: pagination (Java puro). Qué página se pide: número, tamaño y orden.
 *
 * Viaja igual del controller al repository: el controller la recibe ya validada
 * (shared.web.PageQueryArgumentResolver la construye desde ?page&size&sort), el
 * service la pasa tal cual y el repository la traduce a su tecnología (JpaPaging para JPA).
 * Ni el service ni el contrato del repository conocen Spring Data.
 *
 * Las comprobaciones de aquí son de programación (un page negativo es un error del
 * código, no del cliente): la entrada del cliente ya llegó validada con mensajes claros.
 *
 * page: número de página, desde 0
 * size: elementos por página
 * sort: criterios de orden, en orden de prioridad; vacío = el orden por defecto del listado
 */
public record PageQuery(int page, int size, List<SortOrder> sort) {

    public PageQuery {
        if (page < 0) {
            throw new IllegalArgumentException("page debe ser mayor o igual que 0: " + page);
        }
        if (size < 1) {
            throw new IllegalArgumentException("size debe ser mayor que 0: " + size);
        }
        sort = sort == null ? List.of() : List.copyOf(sort);
    }

    public static PageQuery of(int page, int size, SortOrder... sort) {
        return new PageQuery(page, size, List.of(sort));
    }
}
