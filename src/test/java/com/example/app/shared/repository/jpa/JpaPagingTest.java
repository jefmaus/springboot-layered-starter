package com.example.app.shared.repository.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.shared.exception.InvalidRequestException;
import com.example.app.shared.pagination.PageQuery;
import com.example.app.shared.pagination.PageResult;
import com.example.app.shared.pagination.SortOrder;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class JpaPagingTest {

    private static final Map<String, String> SORTABLE = Map.of("createdAt", "createdAt", "total", "totalAmount");
    private static final List<SortOrder> DEFAULT = List.of(SortOrder.desc("createdAt"));

    @Test
    @DisplayName("Sin sort usa el orden por defecto y desempata por id")
    void defaultSortPlusTieBreaker() {
        Pageable pageable = JpaPaging.toPageable(PageQuery.of(1, 10), SORTABLE, DEFAULT);

        assertThat(pageable.getPageNumber()).isEqualTo(1);
        assertThat(pageable.getPageSize()).isEqualTo(10);
        assertThat(pageable.getSort()).containsExactly(Sort.Order.desc("createdAt"), Sort.Order.asc("id"));
    }

    @Test
    @DisplayName("Traduce el nombre del API a la propiedad de la entity")
    void translatesApiNames() {
        Pageable pageable = JpaPaging.toPageable(PageQuery.of(0, 5, SortOrder.asc("total")), SORTABLE, DEFAULT);

        assertThat(pageable.getSort()).containsExactly(Sort.Order.asc("totalAmount"), Sort.Order.asc("id"));
    }

    @Test
    @DisplayName("Si ya se ordena por id, no lo repite")
    void noDuplicateTieBreaker() {
        Map<String, String> withId = Map.of("id", "id");

        Pageable pageable = JpaPaging.toPageable(PageQuery.of(0, 5, SortOrder.desc("id")), withId, List.of());

        assertThat(pageable.getSort()).containsExactly(Sort.Order.desc("id"));
    }

    @Test
    @DisplayName("Un campo fuera de la lista → 400 con los valores permitidos ordenados")
    void rejectsUnknownField() {
        assertThatThrownBy(() -> JpaPaging.toPageable(PageQuery.of(0, 5, SortOrder.asc("password")), SORTABLE, DEFAULT))
                .isInstanceOf(InvalidRequestException.class)
                .satisfies(ex -> assertThat(((InvalidRequestException) ex).properties())
                        .containsEntry(
                                "errors",
                                Map.of(
                                        "sort",
                                        "no se puede ordenar por 'password'; valores permitidos: createdAt, total")));
    }

    @Test
    @DisplayName("Convierte la página de Spring Data en PageResult transformando cada fila")
    void toPageResult() {
        PageQuery query = PageQuery.of(0, 2);
        PageImpl<Integer> springPage = new PageImpl<>(List.of(1, 2), PageRequest.of(0, 2), 5);

        PageResult<String> result = JpaPaging.toPageResult(springPage, query, n -> "#" + n);

        assertThat(result.content()).containsExactly("#1", "#2");
        assertThat(result.totalElements()).isEqualTo(5);
        assertThat(result.totalPages()).isEqualTo(3);
    }
}
