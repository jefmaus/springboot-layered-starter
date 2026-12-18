package com.example.app.products.repository.jpa;

import com.example.app.products.entity.ProductEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Capa: repository.jpa. Spring Data genera la implementación; solo la usa JpaProductRepository. */
public interface SpringDataProductRepository extends JpaRepository<ProductEntity, UUID> {

    Optional<ProductEntity> findBySku(String sku);

    /** Camino de solo lectura: solo las columnas del listado. Un filtro null no filtra. */
    @Query(value = """
                    select new com.example.app.products.repository.jpa.ProductSummaryRow(
                        p.id, p.sku, p.name, p.price, p.active)
                    from ProductEntity p
                    where (:active is null or p.active = :active)
                    """, countQuery = """
                    select count(p) from ProductEntity p
                    where (:active is null or p.active = :active)
                    """)
    Page<ProductSummaryRow> findSummaries(Boolean active, Pageable pageable);
}
