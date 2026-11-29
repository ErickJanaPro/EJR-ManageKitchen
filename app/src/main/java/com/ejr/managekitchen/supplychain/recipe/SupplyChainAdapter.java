package com.ejr.managekitchen.supplychain.recipe;

import com.ejr.managekitchen.common.exception.NotFoundException;
import com.ejr.managekitchen.operations.order.port.DishSnapshot;
import com.ejr.managekitchen.operations.order.port.MenuCatalogPort;
import com.ejr.managekitchen.operations.order.port.OrderLine;
import com.ejr.managekitchen.operations.order.port.StockPort;
import com.ejr.managekitchen.supplychain.stock.StockService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Implémentation réelle des contrats du domaine operations (voir doc/CONTRATS_OPERATIONS.md).
 * Active quand {@code app.stubs.supplychain=false}, en remplacement de {@code StubSupplyChainAdapter}.
 * <p>
 * IMPORTANT : {@link #consumeIngredientsFor} rejoint la transaction de la commande (REQUIRED, jamais
 * REQUIRES_NEW) : si le stock est insuffisant, la commande ET toutes les sorties de stock sont annulées.
 */
@Component
@ConditionalOnProperty(prefix = "app.stubs", name = "supplychain", havingValue = "false")
public class SupplyChainAdapter implements MenuCatalogPort, StockPort {

    private static final String REASON = "Consommation automatique (commande)";

    private final DishService dishService;
    private final DishRepository dishRepository;
    private final StockService stockService;

    public SupplyChainAdapter(DishService dishService, DishRepository dishRepository, StockService stockService) {
        this.dishService = dishService;
        this.dishRepository = dishRepository;
        this.stockService = stockService;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DishSnapshot> findDish(Long dishId) {
        return dishService.find(dishId)
                .map(d -> new DishSnapshot(d.id(), d.name(), d.price(), d.available()));
    }

    @Override
    @Transactional
    public void consumeIngredientsFor(List<OrderLine> lines) {
        // Quantité commandée par plat (un même plat peut apparaître sur plusieurs lignes)
        Map<Long, Integer> orderedByDish = new LinkedHashMap<>();
        lines.forEach(l -> orderedByDish.merge(l.dishId(), l.quantity(), Integer::sum));

        List<Dish> found = dishRepository.findAllWithLinesByIdIn(orderedByDish.keySet());
        Set<Long> foundIds = found.stream().map(Dish::getId).collect(Collectors.toSet());
        for (Long dishId : orderedByDish.keySet()) {
            if (!foundIds.contains(dishId)) {
                throw new NotFoundException("Plat introuvable : " + dishId);
            }
        }

        // Besoin total par ingrédient, trié par id : ordre de verrouillage identique pour toutes les commandes
        Map<Long, BigDecimal> needed = new TreeMap<>();
        for (Dish dish : found) {
            BigDecimal portions = BigDecimal.valueOf(orderedByDish.get(dish.getId()));
            for (RecipeLine line : dish.getLines()) {
                needed.merge(line.getIngredient().getId(), line.getQuantity().multiply(portions), BigDecimal::add);
            }
        }
        needed.forEach((ingredientId, quantity) -> stockService.consume(ingredientId, quantity, REASON));
    }
}
