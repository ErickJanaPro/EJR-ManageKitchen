package com.ejr.managekitchen.supplychain.stock;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    List<StockMovement> findByIngredientIdOrderByCreatedAtDescIdDesc(Long ingredientId);

    /** Journal global : mouvements les plus récents d'abord. */
    @Query("select m from StockMovement m join fetch m.ingredient order by m.createdAt desc, m.id desc")
    List<StockMovement> findRecent(Pageable pageable);

    /** Valeur signée (variation x prix unitaire) des mouvements d'un type sur [from, to[. */
    @Query("""
            select coalesce(sum(m.delta * coalesce(m.unitPrice, i.unitPrice)), 0)
            from StockMovement m join m.ingredient i
            where m.type = :type and m.createdAt >= :from and m.createdAt < :to
            """)
    BigDecimal sumValue(@Param("type") MovementType type,
                        @Param("from") LocalDateTime from,
                        @Param("to") LocalDateTime to);

    /** Idem, en ne comptant que les variations NÉGATIVES (ex. écarts d'inventaire = pertes). */
    @Query("""
            select coalesce(sum(m.delta * coalesce(m.unitPrice, i.unitPrice)), 0)
            from StockMovement m join m.ingredient i
            where m.type = :type and m.delta < 0 and m.createdAt >= :from and m.createdAt < :to
            """)
    BigDecimal sumNegativeValue(@Param("type") MovementType type,
                                @Param("from") LocalDateTime from,
                                @Param("to") LocalDateTime to);
}
