package com.example.app.shared.web;

import com.example.app.shared.config.PaginationProperties;
import com.example.app.shared.exception.InvalidRequestException;
import com.example.app.shared.pagination.Direction;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.SortOrder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Capa: shared.web. Llena cualquier parámetro PageQuery de un controller desde la URL:
 *
 *   GET /api/orders?page=0&size=20&sort=createdAt,desc&sort=customerId
 *
 *   - page: desde 0. Por defecto 0.
 *   - size: entre 1 y app.pagination.max-size. Por defecto app.pagination.default-size.
 *   - sort: campo o campo,asc|desc; se puede repetir. Sin sort, el
 *     listado usa su orden por defecto. Qué campos se aceptan lo decide cada repository.
 *
 * Un valor inválido no llega al controller: se responde 400 con todos los errores juntos,
 * en el mismo formato que la validación del JSON. Así el controller solo declara
 * PageQuery page y no repite validaciones.
 */
public class PageQueryArgumentResolver implements HandlerMethodArgumentResolver {

    private static final Pattern PROPERTY = Pattern.compile("[A-Za-z][A-Za-z0-9]*");

    private final PaginationProperties properties;

    public PageQueryArgumentResolver(PaginationProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return PageQuery.class.equals(parameter.getParameterType());
    }

    @Override
    public PageQuery resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest,
            WebDataBinderFactory binderFactory) {
        Map<String, String> errors = new LinkedHashMap<>();

        int page = parseInt(webRequest.getParameter("page"), 0, "page", errors);
        if (!errors.containsKey("page") && page < 0) {
            errors.put("page", "debe ser mayor o igual que 0");
        }

        int size = parseInt(webRequest.getParameter("size"), properties.defaultSize(), "size", errors);
        if (!errors.containsKey("size") && (size < 1 || size > properties.maxSize())) {
            errors.put("size", "debe estar entre 1 y " + properties.maxSize());
        }

        List<SortOrder> sort = parseSort(webRequest.getParameterValues("sort"), errors);

        if (!errors.isEmpty()) {
            throw new InvalidRequestException(errors);
        }
        return new PageQuery(page, size, sort);
    }

    private static int parseInt(String value, int defaultValue, String field, Map<String, String> errors) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            errors.put(field, "debe ser un número entero");
            return defaultValue;
        }
    }

    /** createdAt → asc; createdAt,desc → desc. Cualquier otra forma es un error. */
    private static List<SortOrder> parseSort(String[] values, Map<String, String> errors) {
        List<SortOrder> sort = new ArrayList<>();
        if (values == null) {
            return sort;
        }
        for (String value : values) {
            String[] parts = value.split(",", -1);
            String property = parts[0].trim();
            if (parts.length > 2 || !PROPERTY.matcher(property).matches()) {
                errors.putIfAbsent("sort", "formato esperado: campo o campo,asc|desc (recibido: '" + value + "')");
                continue;
            }
            Direction direction = Direction.ASC;
            if (parts.length == 2) {
                String requested = parts[1].trim().toUpperCase(Locale.ROOT);
                if (!requested.equals("ASC") && !requested.equals("DESC")) {
                    errors.putIfAbsent("sort", "la dirección debe ser asc o desc (recibido: '" + value + "')");
                    continue;
                }
                direction = Direction.valueOf(requested);
            }
            sort.add(new SortOrder(property, direction));
        }
        return sort;
    }
}
