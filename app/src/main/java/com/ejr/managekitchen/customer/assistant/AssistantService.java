package com.ejr.managekitchen.customer.assistant;

import com.ejr.managekitchen.common.security.AuthenticatedUser;
import com.ejr.managekitchen.common.security.Role;
import com.ejr.managekitchen.customer.assistant.dto.ChatRequest;
import com.ejr.managekitchen.customer.assistant.dto.ChatResponse;
import com.ejr.managekitchen.customer.assistant.dto.SuggestedDishDto;
import com.ejr.managekitchen.customer.menu.CustomerMenuService;
import com.ejr.managekitchen.customer.menu.dto.MenuDTO;
import com.ejr.managekitchen.customer.profile.Allergen;
import com.ejr.managekitchen.customer.profile.DietType;
import com.ejr.managekitchen.customer.recommendation.RecommendationService;
import com.ejr.managekitchen.customer.recommendation.dto.RecommendationsResponse;
import com.ejr.managekitchen.customer.recommendation.dto.RecommendedDishResponse;
import com.ejr.managekitchen.operations.order.DishSalesView;
import com.ejr.managekitchen.operations.order.OrderQueryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * F10 — Assistant culinaire IA (Google Gemini) avec contexte temps réel
 * (menu en stock + profil F9a/F9b) et bascule automatique en mode dégradé
 * (« Nos suggestions du chef » via F9b et {@link OrderQueryService#bestSellers}).
 */
@Service
@Transactional(readOnly = true)
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    private static final int MAX_SUGGESTED_DISHES = 3;

    private final GeminiClient geminiClient;
    private final CustomerMenuService menuService;
    private final RecommendationService recommendationService;
    private final OrderQueryService orderQueryService;

    public AssistantService(GeminiClient geminiClient,
                            CustomerMenuService menuService,
                            RecommendationService recommendationService,
                            OrderQueryService orderQueryService) {
        this.geminiClient = geminiClient;
        this.menuService = menuService;
        this.recommendationService = recommendationService;
        this.orderQueryService = orderQueryService;
    }

    public ChatResponse chat(AuthenticatedUser user, ChatRequest request) {
        List<MenuDTO> availableDishes = menuService.getMenu().stream()
                .filter(MenuDTO::disponible)
                .toList();

        RecommendationsResponse recommendations = (user != null && user.hasRole(Role.CLIENT))
                ? recommendationService.getRecommendations(user)
                : null;

        List<DishSalesView> bestSellers = safeBestSellers();

        try {
            String systemPrompt = buildSystemPrompt(availableDishes, recommendations, bestSellers);
            String reply = geminiClient.generateReply(systemPrompt, request.history(), request.message());
            List<SuggestedDishDto> mentioned = extractMentionedDishes(reply, availableDishes, recommendations);
            return new ChatResponse(reply, false, "Assistant IA Gemini", mentioned);
        } catch (GeminiUnavailableException ex) {
            log.warn("Assistant IA en mode dégradé : {}", ex.getMessage());
            return buildFallbackResponse(request.message(), availableDishes, recommendations, bestSellers);
        }
    }

    private List<DishSalesView> safeBestSellers() {
        try {
            List<DishSalesView> rows = orderQueryService.bestSellers(5);
            return rows != null ? rows : List.of();
        } catch (Exception ex) {
            log.warn("Impossible de récupérer les best-sellers : {}", ex.getMessage());
            return List.of();
        }
    }

    private String buildSystemPrompt(List<MenuDTO> availableDishes,
                                     RecommendationsResponse recommendations,
                                     List<DishSalesView> bestSellers) {
        StringBuilder sb = new StringBuilder();
        sb.append("""
                Tu es l'assistant culinaire officiel d'EJR Kitchen — Paris Centre (12 Rue des Archives, 75004 Paris).
                Infos pratiques : livraison dans un rayon de 15 km, retrait sur place en ~15 min, réservations midi (12h00, 12h45, 13h30) et soir (19h30, 20h30, 21h30).
                Règles strictes :
                - Réponds toujours en français, de manière chaleureuse, claire et concise (5 phrases maximum).
                - Ne propose JAMAIS un plat qui ne figure pas dans la carte disponible ci-dessous.
                - N'invente jamais de prix, d'ingrédient ou d'allergène.
                - Si le client a un profil alimentaire ou des allergies, ne recommande que les plats compatibles et alerte-le poliment si sa demande entre en conflit.
                - Cite le nom exact des plats recommandés pour que le client puisse les ajouter facilement au panier.

                """);

        sb.append("=== CARTE ACTUELLEMENT DISPONIBLE EN STOCK ===\n");
        if (availableDishes.isEmpty()) {
            sb.append("Aucun plat n'est actuellement disponible en stock.\n");
        } else {
            for (MenuDTO dish : availableDishes) {
                sb.append("- ").append(dish.nom())
                        .append(" (").append(dish.prix()).append(" €)");
                if (dish.categorie() != null && !dish.categorie().isBlank()) {
                    sb.append(" [").append(dish.categorie()).append("]");
                }
                if (dish.description() != null && !dish.description().isBlank()) {
                    sb.append(" : ").append(dish.description());
                }
                if (!dish.regimes().isEmpty()) {
                    sb.append(" | Régimes : ").append(String.join(", ", dish.regimes()));
                }
                if (!dish.allergenes().isEmpty()) {
                    sb.append(" | Allergènes : ").append(String.join(", ", dish.allergenes()));
                }
                sb.append("\n");
            }
        }

        if (recommendations != null && recommendations.profileConfigured()) {
            sb.append("\n=== PROFIL ALIMENTAIRE DU CLIENT CONNECTÉ ===\n");
            sb.append("Régime : ").append(recommendations.dietType()).append("\n");
            if (!recommendations.excludedAllergens().isEmpty()) {
                sb.append("Allergènes à exclure impérativement : ")
                        .append(recommendations.excludedAllergens()).append("\n");
            }
            if (recommendations.dislikedIngredients() != null && !recommendations.dislikedIngredients().isBlank()) {
                sb.append("Ingrédients à éviter / préférences : ")
                        .append(recommendations.dislikedIngredients()).append("\n");
            }
            List<String> compatibleNames = recommendations.recommendations().stream()
                    .map(r -> r.dish().nom())
                    .toList();
            sb.append("Plats 100% compatibles avec ce profil : ")
                    .append(compatibleNames.isEmpty() ? "Aucun aujourd'hui" : String.join(", ", compatibleNames))
                    .append("\n");
        }

        if (!bestSellers.isEmpty()) {
            sb.append("\n=== PLATS LES PLUS COMMANDÉS (BEST-SELLERS) ===\n");
            for (DishSalesView sale : bestSellers) {
                sb.append("- ").append(sale.getDishName())
                        .append(" (").append(sale.getTotalQuantity()).append(" ventes)\n");
            }
        }

        return sb.toString();
    }

    private List<SuggestedDishDto> extractMentionedDishes(String reply,
                                                          List<MenuDTO> availableDishes,
                                                          RecommendationsResponse recommendations) {
        String normalizedReply = normalize(reply);

        Map<Long, String> reasonById = new HashMap<>();
        List<MenuDTO> pool;
        if (recommendations != null && recommendations.profileConfigured()) {
            pool = recommendations.recommendations().stream()
                    .map(RecommendedDishResponse::dish)
                    .toList();
            for (RecommendedDishResponse r : recommendations.recommendations()) {
                String label = r.reasons().isEmpty() ? "Compatible avec votre profil" : String.join(" · ", r.reasons());
                reasonById.put(r.dish().id(), label);
            }
        } else {
            pool = availableDishes;
        }

        List<SuggestedDishDto> found = new ArrayList<>();
        for (MenuDTO dish : pool) {
            String normalizedName = normalize(dish.nom());
            if (!normalizedName.isEmpty() && normalizedReply.contains(normalizedName)) {
                found.add(SuggestedDishDto.from(dish, reasonById.getOrDefault(dish.id(), "Suggéré par l'assistant")));
                if (found.size() >= MAX_SUGGESTED_DISHES) {
                    break;
                }
            }
        }
        return found;
    }

    private ChatResponse buildFallbackResponse(String userMessage,
                                               List<MenuDTO> availableDishes,
                                               RecommendationsResponse recommendations,
                                               List<DishSalesView> bestSellers) {
        if (availableDishes.isEmpty()) {
            return new ChatResponse(
                    "Notre assistant IA est momentanément indisponible et aucun plat n'est actuellement en stock. Revenez très vite !",
                    true,
                    "Nos suggestions du chef",
                    List.of()
            );
        }

        Map<Long, Integer> bestSellerRank = new HashMap<>();
        for (int i = 0; i < bestSellers.size(); i++) {
            bestSellerRank.putIfAbsent(bestSellers.get(i).getDishId(), i);
        }

        // Cas 1 : Client connecté avec profil alimentaire F9a configuré
        if (recommendations != null && recommendations.profileConfigured()) {
            List<RecommendedDishResponse> compatible = recommendations.recommendations().stream()
                    .sorted(Comparator
                            .comparingInt((RecommendedDishResponse r) -> bestSellerRank.getOrDefault(r.dish().id(), 999))
                            .thenComparing(Comparator.comparingInt(RecommendedDishResponse::matchScore).reversed()))
                    .limit(MAX_SUGGESTED_DISHES)
                    .toList();

            if (compatible.isEmpty()) {
                return new ChatResponse(
                        "L'assistant IA est temporairement indisponible. Aucun plat actuellement en stock ne correspond à l'ensemble de vos restrictions alimentaires — vous pouvez ajuster vos préférences dans votre profil.",
                        true,
                        "Nos suggestions du chef (profil F9)",
                        List.of()
                );
            }

            List<SuggestedDishDto> suggestions = compatible.stream()
                    .map(r -> SuggestedDishDto.from(
                            r.dish(),
                            bestSellerRank.containsKey(r.dish().id())
                                    ? "Best-seller · " + String.join(" · ", r.reasons())
                                    : String.join(" · ", r.reasons())))
                    .toList();

            String reply = "L'assistant IA est momentanément indisponible, mais voici nos suggestions du chef compatibles avec votre profil :\n"
                    + formatDishBulletList(suggestions);

            return new ChatResponse(reply, true, "Nos suggestions du chef (profil F9)", suggestions);
        }

        // Cas 2 : Visiteur ou profil non configuré (filtrage rapide sur la question + best-sellers)
        List<MenuDTO> filtered = applyQuickMessageFilters(userMessage, availableDishes);
        List<MenuDTO> pool = filtered.isEmpty() ? availableDishes : filtered;

        Map<Long, MenuDTO> ordered = new LinkedHashMap<>();
        for (DishSalesView sale : bestSellers) {
            pool.stream()
                    .filter(d -> Objects.equals(d.id(), sale.getDishId()))
                    .findFirst()
                    .ifPresent(d -> ordered.putIfAbsent(d.id(), d));
        }
        for (MenuDTO dish : pool) {
            if (ordered.size() >= MAX_SUGGESTED_DISHES) {
                break;
            }
            ordered.putIfAbsent(dish.id(), dish);
        }

        List<SuggestedDishDto> suggestions = ordered.values().stream()
                .limit(MAX_SUGGESTED_DISHES)
                .map(d -> SuggestedDishDto.from(
                        d,
                        bestSellerRank.containsKey(d.id()) ? "Plébiscité par nos clients" : "Suggestion du chef"))
                .toList();

        String intro = filtered.isEmpty() && mentionsDietaryConstraint(userMessage)
                ? "L'assistant IA est momentanément indisponible et aucun plat en stock ne correspond exactement à ce filtre. Voici nos suggestions du chef :"
                : "L'assistant IA est momentanément indisponible. Voici nos suggestions du chef du moment :";

        return new ChatResponse(
                intro + "\n" + formatDishBulletList(suggestions),
                true,
                "Nos suggestions du chef",
                suggestions
        );
    }

    private static List<MenuDTO> applyQuickMessageFilters(String message, List<MenuDTO> dishes) {
        String norm = normalize(message);
        List<MenuDTO> result = new ArrayList<>(dishes);

        if (norm.contains("vegan")) {
            result = result.stream().filter(d -> d.regimes().contains(DietType.VEGAN.name())).toList();
        } else if (norm.contains("vegetarien") || norm.contains("vege")) {
            result = result.stream().filter(d -> d.regimes().contains(DietType.VEGETARIEN.name())).toList();
        }
        if (norm.contains("sans porc")) {
            result = result.stream().filter(d -> d.regimes().contains(DietType.SANS_PORC.name())).toList();
        }
        if (norm.contains("sans gluten")) {
            result = result.stream().filter(d -> !d.allergenes().contains(Allergen.GLUTEN.name())).toList();
        }
        if (norm.contains("sans lactose")) {
            result = result.stream().filter(d -> !d.allergenes().contains(Allergen.LACTOSE.name())).toList();
        }
        return result;
    }

    private static boolean mentionsDietaryConstraint(String message) {
        String norm = normalize(message);
        return norm.contains("vegan") || norm.contains("vegetarien") || norm.contains("sans porc")
                || norm.contains("sans gluten") || norm.contains("sans lactose");
    }

    private static String formatDishBulletList(List<SuggestedDishDto> suggestions) {
        StringBuilder sb = new StringBuilder();
        for (SuggestedDishDto s : suggestions) {
            sb.append("• ").append(s.nom())
                    .append(" (").append(s.prix()).append(" €)");
            if (s.reason() != null && !s.reason().isBlank()) {
                sb.append(" — ").append(s.reason());
            }
            sb.append("\n");
        }
        return sb.toString().trim();
    }

    private static String normalize(String input) {
        if (input == null) {
            return "";
        }
        return Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }
}