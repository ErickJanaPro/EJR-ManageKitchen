package com.ejr.managekitchen.supplychain.recipe;

import com.ejr.managekitchen.supplychain.recipe.dto.DishRequest;
import com.ejr.managekitchen.supplychain.recipe.dto.DishResponse;
import com.ejr.managekitchen.supplychain.recipe.dto.RecipeLineRequest;
import com.ejr.managekitchen.supplychain.shared.DuplicateResourceException;
import com.ejr.managekitchen.supplychain.shared.ResourceNotFoundException;
import com.ejr.managekitchen.supplychain.stock.StockItem;
import com.ejr.managekitchen.supplychain.stock.StockItemRepository;
import com.ejr.managekitchen.supplychain.supplier.Ingredient;
import com.ejr.managekitchen.supplychain.supplier.IngredientRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * F3 - Plats, fiches techniques et menu.
 * {@link #availableMenu()} est le point d'entrée pour l'espace client (Dev 3) : plats actifs dont le stock
 * couvre au moins une portion.
 */
@Service
@Transactional
public class DishService {

    private final DishRepository dishes;
    private final IngredientRepository ingredients;
    private final StockItemRepository stockItems;

    public DishService(DishRepository dishes, IngredientRepository ingredients, StockItemRepository stockItems) {
        this.dishes = dishes;
        this.ingredients = ingredients;
        this.stockItems = stockItems;
    }

    @Transactional(readOnly = true)
    public List<DishResponse> findAll() {
        return toResponses(dishes.findAllWithLines());
    }

    /** Menu proposé aux clients : plats disponibles uniquement. */
    @Transactional(readOnly = true)
    public List<DishResponse> availableMenu() {
        return findAll().stream().filter(DishResponse::available).toList();
    }

    @Transactional(readOnly = true)
    public Optional<DishResponse> find(Long id) {
        return dishes.findWithLinesById(id).map(d -> toResponses(List.of(d)).get(0));
    }

    @Transactional(readOnly = true)
    public DishResponse get(Long id) {
        return find(id).orElseThrow(() -> notFound(id));
    }

    public DishResponse create(DishRequest r) {
        if (dishes.existsByNameIgnoreCase(r.name())) {
            throw new DuplicateResourceException("Un plat nommé '" + r.name() + "' existe déjà");
        }
        Dish dish = new Dish(r.name(), r.description(), r.price(), r.imageUrl(), r.category(),
                r.active() == null || r.active(), r.allergens(), r.diets());
        applyLines(dish, r.lines());
        dishes.save(dish);
        return toResponses(List.of(dish)).get(0);
    }

    public DishResponse update(Long id, DishRequest r) {
        Dish dish = dishes.findWithLinesById(id).orElseThrow(() -> notFound(id));
        if (dishes.existsByNameIgnoreCaseAndIdNot(r.name(), id)) {
            throw new DuplicateResourceException("Un plat nommé '" + r.name() + "' existe déjà");
        }
        dish.update(r.name(), r.description(), r.price(), r.imageUrl(), r.category(),
                r.active() == null || r.active(), r.allergens(), r.diets());
        applyLines(dish, r.lines());
        dishes.flush();
        return toResponses(List.of(dish)).get(0);
    }

    public void delete(Long id) {
        dishes.delete(dishes.findById(id).orElseThrow(() -> notFound(id)));
    }

    private void applyLines(Dish dish, List<RecipeLineRequest> lines) {
        Map<Long, BigDecimal> wanted = new LinkedHashMap<>();
        for (RecipeLineRequest l : lines) {
            if (wanted.put(l.ingredientId(), l.quantity()) != null) {
                throw new DuplicateResourceException(
                        "Ingrédient en double dans la recette : " + l.ingredientId());
            }
        }
        Map<Long, Ingredient> byId = ingredients.findAllById(wanted.keySet()).stream()
                .collect(Collectors.toMap(Ingredient::getId, i -> i));
        for (Long ingredientId : wanted.keySet()) {
            if (!byId.containsKey(ingredientId)) {
                throw new ResourceNotFoundException("Ingrédient introuvable : " + ingredientId);
            }
        }
        dish.syncLines(wanted, byId);
    }

    /** Une seule requête pour lire le stock de tous les ingrédients concernés. */
    private List<DishResponse> toResponses(List<Dish> list) {
        Set<Long> ingredientIds = new HashSet<>();
        list.forEach(d -> d.getLines().forEach(l -> ingredientIds.add(l.getIngredient().getId())));
        Map<Long, BigDecimal> stock = new HashMap<>();
        if (!ingredientIds.isEmpty()) {
            for (StockItem s : stockItems.findByIngredientIdIn(ingredientIds)) {
                stock.put(s.getIngredient().getId(), s.getQuantity());
            }
        }
        return list.stream().map(d -> DishResponse.from(d, stock)).toList();
    }

    private static ResourceNotFoundException notFound(Long id) {
        return new ResourceNotFoundException("Plat introuvable : " + id);
    }
}
