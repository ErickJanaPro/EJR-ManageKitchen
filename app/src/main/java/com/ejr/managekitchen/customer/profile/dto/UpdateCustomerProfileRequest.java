package com.ejr.managekitchen.customer.profile.dto;

import com.ejr.managekitchen.customer.profile.Allergen;
import com.ejr.managekitchen.customer.profile.DietType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record UpdateCustomerProfileRequest(
        @NotNull(message = "Le régime alimentaire est obligatoire")
        DietType dietType,

        Set<Allergen> allergens,

        @Size(max = 255, message = "Les préférences ne peuvent pas dépasser 255 caractères")
        String dislikedIngredients
) {
}