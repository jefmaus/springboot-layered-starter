package com.example.app.shared.pagination;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PageResultTest {

    @ParameterizedTest(name = "{0} elementos de {1} en {1} → {2} páginas")
    @CsvSource({"0, 20, 0", "1, 20, 1", "20, 20, 1", "21, 20, 2", "135, 20, 7"})
    @DisplayName("totalPages se calcula redondeando hacia arriba")
    void totalPages(long totalElements, int size, int expectedPages) {
        PageResult<String> page = PageResult.of(List.of(), PageQuery.of(0, size), totalElements);

        assertThat(page.totalPages()).isEqualTo(expectedPages);
    }

    @Test
    @DisplayName("map convierte el contenido y conserva los números de la página")
    void mapKeepsNumbers() {
        PageResult<Integer> page = PageResult.of(List.of(1, 2), PageQuery.of(3, 2), 8);

        PageResult<String> mapped = page.map(n -> "#" + n);

        assertThat(mapped.content()).containsExactly("#1", "#2");
        assertThat(mapped)
                .extracting(PageResult::page, PageResult::size, PageResult::totalElements, PageResult::totalPages)
                .containsExactly(3, 2, 8L, 4);
    }
}
