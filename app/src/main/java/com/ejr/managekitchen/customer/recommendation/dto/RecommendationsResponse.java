package com.ejr.managekitchen.customer.recommendation.dto;

import com.ejr.managekitchen.customer.profile.Allergen;
import com.ejr.managekitchen.customer.profile.DietType;

import java.util.List;

public record RecommendationsResponse(
        boolean profileConfigured,
        DietType dietType,
        List<Allergen> excludedAllergens,
        String dislikedIngredients,
        int totalAvailableDishes,
        int compatibleCount,
        List<RecommendedDishResponse> recommendations,
        List<ExcludedDishResponse> excludedDishes
) {
}