package com.ejr.managekitchen.customer.recommendation;

import com.ejr.managekitchen.customer.menu.dto.MenuDTO;
import com.ejr.managekitchen.customer.profile.Allergen;
import com.ejr.managekitchen.customer.profile.DietType;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Analyse lexicale des plats du catalogue afin d'en déduire les allergènes potentiels
 * et la compatibilité avec un régime alimentaire ou des ingrédients à éviter.
 */
@Component
public class DishDietaryAnalyzer {

    private static final Map<Allergen, Set<String>> ALLERGEN_KEYWORDS = Map.of(
            Allergen.GLUTEN, Set.of(
                    "gluten", "ble", "farine", "pain", "burger", "brioche", "pates", "pasta",
                    "spaghetti", "tagliatelle", "lasagne", "pizza", "tarte", "quiche", "crouton",
                    "croutons", "tiramisu", "biscuit", "biscuits", "gateau", "chapelure", "pane", "panee", "bao"
            ),
            Allergen.LACTOSE, Set.of(
                    "lactose", "lait", "creme", "cremeux", "cremeuse", "beurre", "fromage",
                    "cheddar", "parmesan", "mozzarella", "burrata", "mascarpone", "emmental",
                    "comte", "chevre", "roquefort", "yaourt", "ricotta", "tiramisu"
            ),
            Allergen.FRUITS_A_COQUE, Set.of(
                    "noix", "noisette", "noisettes", "amande", "amandes", "pistache", "pistaches",
                    "cajou", "pecan", "macadamia", "pignon", "pignons", "praline", "pralines"
            ),
            Allergen.ARACHIDES, Set.of(
                    "arachide", "arachides", "cacahuete", "cacahuetes", "satay"
            ),
            Allergen.OEUFS, Set.of(
                    "oeuf", "oeufs", "mayonnaise", "aioli", "omelette", "carbonara", "tiramisu", "meringue", "brioche"
            ),
            Allergen.SOJA, Set.of(
                    "soja", "tofu", "edamame", "miso", "teriyaki", "tamari"
            ),
            Allergen.CRUSTACES, Set.of(
                    "crustace", "crustaces", "crevette", "crevettes", "gambas", "crabe",
                    "homard", "langoustine", "langouste", "ecrevisse"
            ),
            Allergen.POISSON, Set.of(
                    "poisson", "poissons", "saumon", "thon", "cabillaud", "bar", "dorade",
                    "truite", "sardine", "sardines", "anchois", "maquereau", "colin", "merlu"
            )
    );

    private static final Set<String> PORK_KEYWORDS = Set.of(
            "porc", "bacon", "lard", "lardons", "jambon", "chorizo", "saucisse", "saucisson", "pancetta", "rillettes"
    );

    private static final Set<String> MEAT_KEYWORDS = Set.of(
            "boeuf", "poulet", "volaille", "canard", "dinde", "veau", "agneau", "viande",
            "steak", "entrecote", "bavette", "magret", "lapin", "bolognaise", "merguez"
    );

    private static final List<String> DISLIKE_PREFIXES = List.of(
            "je n aime pas les ", "je n aime pas la ", "je n aime pas le ", "je n aime pas l ", "je n aime pas ",
            "pas de ", "pas d ", "sans ", "eviter les ", "eviter la ", "eviter le ", "eviter ",
            "allergie aux ", "allergie au ", "allergie a la ", "allergie a l ", "allergie "
    );

    public List<Allergen> detectAllergens(MenuDTO dish) {
        Set<String> words = extractWords(dishText(dish));
        EnumSet<Allergen> found = EnumSet.noneOf(Allergen.class);
        for (Map.Entry<Allergen, Set<String>> entry : ALLERGEN_KEYWORDS.entrySet()) {
            if (matchesAny(words, entry.getValue())) {
                found.add(entry.getKey());
            }
        }
        return found.stream()
                .sorted(Comparator.comparingInt(Enum::ordinal))
                .toList();
    }

    public boolean isCompatibleWithDiet(MenuDTO dish, DietType dietType, List<Allergen> detectedAllergens) {
        if (dietType == null || dietType == DietType.AUCUN) {
            return true;
        }
        Set<String> words = extractWords(dishText(dish));
        boolean hasPork = matchesAny(words, PORK_KEYWORDS);
        boolean hasMeat = hasPork || matchesAny(words, MEAT_KEYWORDS);
        boolean hasSeafood = detectedAllergens.contains(Allergen.POISSON)
                || detectedAllergens.contains(Allergen.CRUSTACES);

        return switch (dietType) {
            case AUCUN -> true;
            case SANS_PORC -> !hasPork;
            case PESCETARIEN -> !hasMeat;
            case VEGETARIEN -> !hasMeat && !hasSeafood;
            case VEGAN -> !hasMeat
                    && !hasSeafood
                    && !detectedAllergens.contains(Allergen.LACTOSE)
                    && !detectedAllergens.contains(Allergen.OEUFS)
                    && !words.contains("miel");
        };
    }

    public List<String> findMatchedDislikes(MenuDTO dish, String dislikedIngredients) {
        if (dislikedIngredients == null || dislikedIngredients.isBlank()) {
            return List.of();
        }
        String normalizedDish = normalize(dishText(dish));
        Set<String> dishWords = extractWords(dishText(dish));

        List<String> matched = new ArrayList<>();
        String[] segments = dislikedIngredients.split("[,;\\n/]+");
        for (String rawSegment : segments) {
            String cleaned = stripDislikePrefix(normalize(rawSegment));
            if (cleaned.length() < 3) {
                continue;
            }
            if (cleaned.contains(" ")) {
                if (normalizedDish.contains(cleaned)) {
                    matched.add(rawSegment.trim());
                }
            } else if (matchesStem(dishWords, cleaned)) {
                matched.add(rawSegment.trim());
            }
        }
        return matched;
    }

    public boolean mentionsPlantForward(MenuDTO dish) {
        Set<String> words = extractWords(dishText(dish));
        return matchesAny(words, Set.of("vegetarien", "vegetarienne", "vegan", "legumes", "saison", "salade"));
    }

    private static String dishText(MenuDTO dish) {
        String nom = dish.nom() != null ? dish.nom() : "";
        String desc = dish.description() != null ? dish.description() : "";
        return nom + " " + desc;
    }

    private static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String stripped = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
        return stripped.replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static Set<String> extractWords(String input) {
        String normalized = normalize(input);
        if (normalized.isEmpty()) {
            return Set.of();
        }
        return Arrays.stream(normalized.split("\\s+"))
                .filter(w -> !w.isEmpty())
                .collect(Collectors.toSet());
    }

    private static boolean matchesAny(Set<String> words, Set<String> keywords) {
        for (String kw : keywords) {
            if (words.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesStem(Set<String> dishWords, String token) {
        if (dishWords.contains(token)) {
            return true;
        }
        String singular = token.endsWith("s") && token.length() > 3
                ? token.substring(0, token.length() - 1)
                : token;
        return dishWords.contains(singular) || dishWords.contains(singular + "s");
    }

    private static String stripDislikePrefix(String normalizedSegment) {
        String result = normalizedSegment;
        for (String prefix : DISLIKE_PREFIXES) {
            if (result.startsWith(prefix)) {
                result = result.substring(prefix.length()).trim();
                break;
            }
        }
        return result;
    }

    public List<String> compatibleDiets(MenuDTO dish, List<Allergen> detectedAllergens) {
        List<String> compatible = new ArrayList<>();
        for (DietType diet : DietType.values()) {
            if (diet != DietType.AUCUN && isCompatibleWithDiet(dish, diet, detectedAllergens)) {
                compatible.add(diet.name());
            }
        }
        return compatible;
    }
}