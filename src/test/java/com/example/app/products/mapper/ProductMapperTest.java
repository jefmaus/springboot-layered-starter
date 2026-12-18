package com.example.app.products.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.products.model.ProductSummaryFilter;
import com.example.app.shared.exception.InvalidRequestException;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProductMapperTest {

    @Test
    @DisplayName("?active: vacío = todos; true/false sin importar mayúsculas; otra cosa → 400")
    void activeFilter() {
        assertThat(ProductMapper.toSummaryFilter(null)).isEqualTo(ProductSummaryFilter.none());
        assertThat(ProductMapper.toSummaryFilter(" ")).isEqualTo(ProductSummaryFilter.none());
        assertThat(ProductMapper.toSummaryFilter("TRUE")).isEqualTo(new ProductSummaryFilter(true));
        assertThat(ProductMapper.toSummaryFilter(" false ")).isEqualTo(new ProductSummaryFilter(false));
        assertThatThrownBy(() -> ProductMapper.toSummaryFilter("si"))
                .isInstanceOf(InvalidRequestException.class)
                .satisfies(ex -> assertThat(((InvalidRequestException) ex).properties())
                        .containsEntry("errors", Map.of("active", "valores permitidos: true, false")));
    }
}
