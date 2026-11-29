package com.ejr.managekitchen.supplychain.recipe.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Quantité d'ingrédient pour UNE portion (dans l'unité de l'ingrédient). */
public record RecipeLineRequest(
        @NotNull Long ingredientId,
        @NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal quantity
) {
}
