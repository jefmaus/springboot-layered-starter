package com.example.app.shared.repository.jpa;

import com.example.app.shared.exception.InvalidRequestException;
import com.example.app.shared.pagination.Direction;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.pagination.SortOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Capa: repository (utilidad JPA compartida). Traduce entre los tipos propios de paginación
 * (PageQuery, PageResult) y los de Spring Data (Pageable, Page).
 *
 * Solo la usan las implementaciones JPA (<funcionalidad>.repository.jpa): fuera de ese
 * paquete nadie ve Spring Data.
 *
 * Lista de campos ordenables. Cada repository declara qué nombres del API acepta en
 * sort y a qué propiedad de la entity corresponden. Ordenar por cualquier otra cosa responde
 * 400: así el cliente no puede ordenar por columnas internas ni provocar un 500 con un nombre que no
 * existe, y renombrar un campo de la entity no rompe el API.
 */
public final class JpaPaging {

    /** Propiedad de la entity que desempata siempre, para que las páginas sean estables. */
    private static final String TIE_BREAKER = "id";

    private JpaPaging() {}

    /**
     * query: lo que pidió el cliente
     * sortableFields: nombre en el API → propiedad de la entity
     * defaultSort: orden cuando el cliente no envía sort (nombres del API)
     * Lanza InvalidRequestException si se pide ordenar por un campo que no está en la lista
     */
    public static Pageable toPageable(
            PageQuery query, Map<String, String> sortableFields, List<SortOrder> defaultSort) {
        List<SortOrder> requested = query.sort().isEmpty() ? defaultSort : query.sort();
        List<Sort.Order> orders = new ArrayList<>();
        for (SortOrder order : requested) {
            String property = sortableFields.get(order.property());
            if (property == null) {
                throw new InvalidRequestException(
                        "sort",
                        "no se puede ordenar por '%s'; valores permitidos: %s"
                                .formatted(
                                        order.property(), String.join(", ", new TreeSet<>(sortableFields.keySet()))));
            }
            orders.add(new Sort.Order(toSpring(order.direction()), property));
        }
        if (orders.stream().noneMatch(o -> o.getProperty().equals(TIE_BREAKER))) {
            orders.add(Sort.Order.asc(TIE_BREAKER));
        }
        return PageRequest.of(query.page(), query.size(), Sort.by(orders));
    }

    /** Convierte la página de Spring Data en la propia, transformando cada fila con mapper. */
    public static <R, T> PageResult<T> toPageResult(Page<R> page, PageQuery query, Function<R, T> mapper) {
        List<T> content = page.getContent().stream().map(mapper).toList();
        return PageResult.of(content, query, page.getTotalElements());
    }

    private static Sort.Direction toSpring(Direction direction) {
        return direction == Direction.ASC ? Sort.Direction.ASC : Sort.Direction.DESC;
    }
}
