package com.ejr.managekitchen.customer.recommendation;

import com.ejr.managekitchen.common.security.AuthenticatedUser;
import com.ejr.managekitchen.customer.menu.CustomerMenuMockService;
import com.ejr.managekitchen.customer.menu.dto.MenuDTO;
import com.ejr.managekitchen.customer.profile.Allergen;
import com.ejr.managekitchen.customer.profile.CustomerProfileService;
import com.ejr.managekitchen.customer.profile.DietType;
import com.ejr.managekitchen.customer.profile.dto.CustomerProfileResponse;
import com.ejr.managekitchen.customer.recommendation.dto.ExcludedDishResponse;
import com.ejr.managekitchen.customer.recommendation.dto.RecommendationsResponse;
import com.ejr.managekitchen.customer.recommendation.dto.RecommendedDishResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * F9b — Moteur de recommandations personnalisées basé sur le profil alimentaire (F9a)
 * et les plats disponibles du menu. Sert également de fallback déterministe à F10.
 */
@Service
@Transactional(readOnly = true)
public class RecommendationService {

    private static final BigDecimal ACCESSIBLE_PRICE_THRESHOLD = new BigDecimal("13.00");

    private static final Map<DietType, String> DIET_LABELS = Map.of(
            DietType.VEGETARIEN, "végétarien",
            DietType.VEGAN, "vegan",
            DietType.PESCETARIEN, "pescétarien",
            DietType.SANS_PORC, "sans porc"
    );

    private static final Map<Allergen, String> ALLERGEN_LABELS = Map.of(
            Allergen.GLUTEN, "Gluten",
            Allergen.LACTOSE, "Lactose",
            Allergen.FRUITS_A_COQUE, "Fruits à coque",
            Allergen.ARACHIDES, "Arachides",
            Allergen.OEUFS, "Œufs",
            Allergen.SOJA, "Soja",
            Allergen.CRUSTACES, "Crustacés",
            Allergen.POISSON, "Poisson"
    );

    private final CustomerMenuMockService menuService;
    private final CustomerProfileService profileService;
    private final DishDietaryAnalyzer dietaryAnalyzer;

    public RecommendationService(CustomerMenuMockService menuService,
                                 CustomerProfileService profileService,
                                 DishDietaryAnalyzer dietaryAnalyzer) {
        this.menuService = menuService;
        this.profileService = profileService;
        this.dietaryAnalyzer = dietaryAnalyzer;
    }

    public RecommendationsResponse getRecommendations(AuthenticatedUser client) {
        return getRecommendationsForClient(client.id());
    }

    public RecommendationsResponse getRecommendationsForClient(Long clientId) {
        CustomerProfileResponse profile = profileService.getProfileByClientId(clientId);
        List<MenuDTO> availableDishes = menuService.getAvailableMenu().stream()
                .filter(MenuDTO::disponible)
                .toList();

        List<RecommendedDishResponse> recommended = new ArrayList<>();
        List<ExcludedDishResponse> excluded = new ArrayList<>();

        for (MenuDTO dish : availableDishes) {
            List<Allergen> detectedAllergens = dietaryAnalyzer.detectAllergens(dish);
            List<String> exclusionReasons = evaluateExclusions(dish, profile, detectedAllergens);

            if (!exclusionReasons.isEmpty()) {
                excluded.add(new ExcludedDishResponse(dish.id(), dish.nom(), exclusionReasons));
                continue;
            }

            int score = computeScore(dish, profile);
            List<String> reasons = buildReasons(dish, profile);
            recommended.add(new RecommendedDishResponse(dish, score, reasons, detectedAllergens));
        }

        recommended.sort(Comparator
                .comparingInt(RecommendedDishResponse::matchScore).reversed()
                .thenComparing(r -> r.dish().id()));

        return new RecommendationsResponse(
                profile.configured(),
                profile.dietType(),
                profile.allergens(),
                profile.dislikedIngredients(),
                availableDishes.size(),
                recommended.size(),
                recommended,
                excluded
        );
    }

    private List<String> evaluateExclusions(MenuDTO dish,
                                            CustomerProfileResponse profile,
                                            List<Allergen> detectedAllergens) {
        List<String> reasons = new ArrayList<>();

        if (!dietaryAnalyzer.isCompatibleWithDiet(dish, profile.dietType(), detectedAllergens)) {
            reasons.add("Non compatible " + DIET_LABELS.getOrDefault(profile.dietType(), profile.dietType().name()));
        }

        List<String> conflictingAllergens = profile.allergens().stream()
                .filter(detectedAllergens::contains)
                .map(a -> ALLERGEN_LABELS.getOrDefault(a, a.name()))
                .toList();
        if (!conflictingAllergens.isEmpty()) {
            reasons.add("Contient : " + String.join(", ", conflictingAllergens));
        }

        List<String> matchedDislikes = dietaryAnalyzer.findMatchedDislikes(dish, profile.dislikedIngredients());
        if (!matchedDislikes.isEmpty()) {
            reasons.add("Ingrédient évité : " + String.join(", ", matchedDislikes));
        }

        return reasons;
    }

    private int computeScore(MenuDTO dish, CustomerProfileResponse profile) {
        int score = 70;
        if (profile.dietType() != DietType.AUCUN) {
            score += 15;
            if ((profile.dietType() == DietType.VEGETARIEN || profile.dietType() == DietType.VEGAN)
                    && dietaryAnalyzer.mentionsPlantForward(dish)) {
                score += 5;
            }
        }
        if (!profile.allergens().isEmpty()) {
            score += 10;
        }
        if (profile.dislikedIngredients() != null && !profile.dislikedIngredients().isBlank()) {
            score += 5;
        }
        if (dish.prix() != null && dish.prix().compareTo(ACCESSIBLE_PRICE_THRESHOLD) <= 0) {
            score += 5;
        }
        return Math.min(100, score);
    }

    private List<String> buildReasons(MenuDTO dish, CustomerProfileResponse profile) {
        List<String> reasons = new ArrayList<>();

        if (profile.dietType() != DietType.AUCUN) {
            reasons.add("Compatible " + DIET_LABELS.getOrDefault(profile.dietType(), profile.dietType().name()));
        }

        if (!profile.allergens().isEmpty()) {
            if (profile.allergens().size() == 1) {
                Allergen only = profile.allergens().get(0);
                reasons.add("Sans " + ALLERGEN_LABELS.getOrDefault(only, only.name()).toLowerCase(java.util.Locale.ROOT));
            } else {
                reasons.add("Sans vos allergènes");
            }
        }

        if (profile.dislikedIngredients() != null && !profile.dislikedIngredients().isBlank()) {
            reasons.add("Conforme à vos goûts");
        }

        if (reasons.isEmpty()) {
            reasons.add(dietaryAnalyzer.mentionsPlantForward(dish) ? "Frais & de saison" : "Suggestion du chef");
        }

        return reasons;
    }
}