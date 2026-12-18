package com.example.app.shared.pagination;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PageQueryTest {

    @Test
    @DisplayName("Guarda página, tamaño y orden; sin sort, la lista queda vacía")
    void keepsValues() {
        PageQuery query = PageQuery.of(2, 50, SortOrder.desc("createdAt"));

        assertThat(query.page()).isEqualTo(2);
        assertThat(query.size()).isEqualTo(50);
        assertThat(query.sort()).containsExactly(new SortOrder("createdAt", Direction.DESC));
        assertThat(new PageQuery(0, 10, null).sort()).isEmpty();
    }

    @Test
    @DisplayName("La lista de orden es una copia inmutable")
    void sortIsImmutableCopy() {
        List<SortOrder> sort = new ArrayList<>(List.of(SortOrder.asc("a")));
        PageQuery query = new PageQuery(0, 10, sort);
        sort.add(SortOrder.asc("b"));

        assertThat(query.sort()).containsExactly(SortOrder.asc("a"));
        assertThatThrownBy(() -> query.sort().add(SortOrder.asc("c")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("page negativo o size menor que 1 son errores de programación")
    void rejectsInvalidValues() {
        assertThatThrownBy(() -> PageQuery.of(-1, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PageQuery.of(0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SortOrder.asc(" ")).isInstanceOf(IllegalArgumentException.class);
    }
}
