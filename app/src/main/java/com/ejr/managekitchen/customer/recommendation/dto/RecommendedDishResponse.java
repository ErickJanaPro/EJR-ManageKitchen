package com.ejr.managekitchen.customer.recommendation.dto;

import com.ejr.managekitchen.customer.menu.dto.MenuDTO;
import com.ejr.managekitchen.customer.profile.Allergen;

import java.util.List;

public record RecommendedDishResponse(
        MenuDTO dish,
        int matchScore,
        List<String> reasons,
        List<Allergen> detectedAllergens
) {
}