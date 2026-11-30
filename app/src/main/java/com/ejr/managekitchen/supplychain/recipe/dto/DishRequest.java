package com.ejr.managekitchen.supplychain.recipe.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import com.ejr.managekitchen.supplychain.recipe.DishAllergen;
import com.ejr.managekitchen.supplychain.recipe.DishDiet;

import java.util.List;
import java.util.Set;

public record DishRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 500) String description,
        @NotNull @DecimalMin("0.0") BigDecimal price,
        @Size(max = 255) String imageUrl,
        @Size(max = 50) String category,
        /** Absent = plat actif. */
        Boolean active,
        /** Absent = aucun allergène déclaré. */
        Set<DishAllergen> allergens,
        /** Régimes compatibles ; absent = aucun. */
        Set<DishDiet> diets,
        @NotNull @Valid List<RecipeLineRequest> lines
) {
}
