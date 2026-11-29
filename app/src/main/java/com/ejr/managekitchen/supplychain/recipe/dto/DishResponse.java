package com.ejr.managekitchen.supplychain.recipe.dto;

import com.ejr.managekitchen.supplychain.recipe.Dish;
import com.ejr.managekitchen.supplychain.recipe.DishAllergen;
import com.ejr.managekitchen.supplychain.recipe.DishDiet;
import com.ejr.managekitchen.supplychain.recipe.RecipeLine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * @param available plat actif ET stock suffisant pour au moins une portion
 * @param cost      coût matière d'une portion (somme quantité x prix unitaire des ingrédients), pour F4 Finances
 */
public record DishResponse(
        Long id,
        String name,
        String description,
        BigDecimal price,
        String imageUrl,
        String category,
        boolean active,
        boolean available,
        BigDecimal cost,
        List<DishAllergen> allergens,
        List<DishDiet> diets,
        List<RecipeLineResponse> lines,
        LocalDateTime createdAt
) {
    /** @param stockByIngredient quantité en stock par id d'ingrédient (absent = 0) */
    public static DishResponse from(Dish d, Map<Long, BigDecimal> stockByIngredient) {
        boolean enoughStock = d.getLines().stream().allMatch(l ->
                stockByIngredient.getOrDefault(l.getIngredient().getId(), BigDecimal.ZERO)
                        .compareTo(l.getQuantity()) >= 0);
        BigDecimal cost = d.getLines().stream()
                .map((RecipeLine l) -> l.getQuantity().multiply(l.getIngredient().getUnitPrice()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        return new DishResponse(d.getId(), d.getName(), d.getDescription(), d.getPrice(), d.getImageUrl(),
                d.getCategory(), d.isActive(), d.isActive() && enoughStock, cost,
                d.getAllergens().stream().sorted().toList(), d.getDiets().stream().sorted().toList(),
                d.getLines().stream().map(RecipeLineResponse::from).toList(), d.getCreatedAt());
    }
}
