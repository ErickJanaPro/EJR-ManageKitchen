package com.ejr.managekitchen.customer.menu;

import com.ejr.managekitchen.customer.menu.dto.MenuDTO;
import com.ejr.managekitchen.customer.profile.Allergen;
import com.ejr.managekitchen.customer.recommendation.DishDietaryAnalyzer;
import com.ejr.managekitchen.supplychain.recipe.DishService;
import com.ejr.managekitchen.supplychain.recipe.dto.DishResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Expose le menu dynamique alimenté par {@link DishService#availableMenu()} (stock temps réel),
 * avec repli sur {@link CustomerMenuMockService} lorsque {@code app.stubs.supplychain=true} (tests).
 */
@Service
@Transactional(readOnly = true)
public class CustomerMenuService {

    private final DishService dishService;
    private final CustomerMenuMockService mockMenuService;
    private final DishDietaryAnalyzer dietaryAnalyzer;
    private final boolean useStub;

    public CustomerMenuService(DishService dishService,
                               CustomerMenuMockService mockMenuService,
                               DishDietaryAnalyzer dietaryAnalyzer,
                               @Value("${app.stubs.supplychain:false}") boolean useStub) {
        this.dishService = dishService;
        this.mockMenuService = mockMenuService;
        this.dietaryAnalyzer = dietaryAnalyzer;
        this.useStub = useStub;
    }

    public List<MenuDTO> getMenu() {
        if (useStub) {
            return mockMenuService.getAvailableMenu().stream()
                    .map(this::enrichStubDish)
                    .toList();
        }
        return dishService.availableMenu().stream()
                .map(CustomerMenuService::fromDishResponse)
                .toList();
    }

    private MenuDTO enrichStubDish(MenuDTO dish) {
        List<Allergen> allergens = dietaryAnalyzer.detectAllergens(dish);
        List<String> allergenNames = allergens.stream().map(Enum::name).toList();
        List<String> diets = dietaryAnalyzer.compatibleDiets(dish, allergens);
        return new MenuDTO(
                dish.id(),
                dish.nom(),
                dish.description(),
                dish.prix(),
                dish.imageUrl(),
                dish.disponible(),
                dish.categorie(),
                allergenNames,
                diets
        );
    }

    static MenuDTO fromDishResponse(DishResponse dish) {
        List<String> allergens = dish.allergens() != null
                ? dish.allergens().stream().map(Enum::name).toList()
                : List.of();
        List<String> diets = dish.diets() != null
                ? dish.diets().stream().map(Enum::name).toList()
                : List.of();
        return new MenuDTO(
                dish.id(),
                dish.name(),
                dish.description() != null ? dish.description() : "",
                dish.price(),
                dish.imageUrl(),
                dish.available(),
                dish.category(),
                allergens,
                diets
        );
    }
}