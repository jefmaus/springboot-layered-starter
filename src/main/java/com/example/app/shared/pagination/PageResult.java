package com.example.app.shared.pagination;

import java.util.List;
import java.util.function.Function;

/**
 * Capa: pagination (Java puro). Una página de resultados y lo que el cliente necesita para pedir la
 * siguiente.
 *
 * Es también la forma del JSON de todos los listados:
 *   {"content": [...], "page": 0, "size": 20, "totalElements": 135, "totalPages": 7}
 *
 * El repository devuelve PageResult<…Summary> (una vista del model), el service la convierte con
 * map(Function) a PageResult<Dto> y el controller la devuelve tal cual.
 */
public record PageResult<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public PageResult {
        content = List.copyOf(content);
        if (page < 0 || size < 1 || totalElements < 0 || totalPages < 0) {
            throw new IllegalArgumentException("página inválida: page=%d size=%d totalElements=%d totalPages=%d"
                    .formatted(page, size, totalElements, totalPages));
        }
    }

    /** Arma la página calculando totalPages a partir del total de elementos. */
    public static <T> PageResult<T> of(List<T> content, PageQuery query, long totalElements) {
        int totalPages = (int) ((totalElements + query.size() - 1) / query.size());
        return new PageResult<>(content, query.page(), query.size(), totalElements, totalPages);
    }

    /** La misma página con cada elemento convertido; los números no cambian. */
    public <R> PageResult<R> map(Function<? super T, ? extends R> mapper) {
        List<R> mapped = content.stream().<R>map(mapper).toList();
        return new PageResult<>(mapped, page, size, totalElements, totalPages);
    }
}
