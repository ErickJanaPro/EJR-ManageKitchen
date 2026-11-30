package com.ejr.managekitchen.supplychain.recipe.dto;

import com.ejr.managekitchen.supplychain.recipe.RecipeLine;

import java.math.BigDecimal;

public record RecipeLineResponse(
        Long ingredientId,
        String ingredientName,
        String unit,
        BigDecimal quantity
) {
    public static RecipeLineResponse from(RecipeLine l) {
        return new RecipeLineResponse(l.getIngredient().getId(), l.getIngredient().getName(),
                l.getIngredient().getUnit(), l.getQuantity());
    }
}
