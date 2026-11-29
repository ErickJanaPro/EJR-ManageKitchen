package com.ejr.managekitchen.supplychain.stock;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StockItemRepository extends JpaRepository<StockItem, Long> {

    @Query("select s from StockItem s join fetch s.ingredient order by s.ingredient.name")
    List<StockItem> findAllWithIngredient();

    @Query("select s from StockItem s join fetch s.ingredient where s.ingredient.id = :ingredientId")
    Optional<StockItem> findByIngredientId(Long ingredientId);

    @Query("select s from StockItem s join fetch s.ingredient where s.ingredient.id in :ids")
    List<StockItem> findByIngredientIdIn(Collection<Long> ids);

    /** Valeur du stock actuel : somme quantité x prix unitaire de l'ingrédient. */
    @Query("select coalesce(sum(s.quantity * s.ingredient.unitPrice), 0) from StockItem s")
    BigDecimal totalValue();
}
