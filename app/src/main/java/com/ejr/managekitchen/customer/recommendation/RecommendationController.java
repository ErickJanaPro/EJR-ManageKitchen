package com.ejr.managekitchen.customer.recommendation;

import com.ejr.managekitchen.common.security.AuthenticatedUser;
import com.ejr.managekitchen.customer.recommendation.dto.RecommendationsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customer/recommendations")
@Tag(name = "Recommandations", description = "F9b — suggestions personnalisées selon le profil alimentaire")
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping
    @PreAuthorize("hasRole('CLIENT')")
    @Operation(summary = "Obtenir les plats recommandés et les plats exclus selon le profil du client connecté")
    public RecommendationsResponse getMyRecommendations(@AuthenticationPrincipal AuthenticatedUser user) {
        return recommendationService.getRecommendations(user);
    }
}