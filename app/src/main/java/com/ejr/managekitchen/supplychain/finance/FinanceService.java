package com.ejr.managekitchen.supplychain.finance;

import com.ejr.managekitchen.operations.order.OrderQueryService;
import com.ejr.managekitchen.supplychain.finance.dto.DishMarginResponse;
import com.ejr.managekitchen.supplychain.finance.dto.FinanceSummaryResponse;
import com.ejr.managekitchen.supplychain.recipe.DishService;
import com.ejr.managekitchen.supplychain.recipe.dto.DishResponse;
import com.ejr.managekitchen.supplychain.shared.InvalidRequestException;
import com.ejr.managekitchen.supplychain.stock.MovementType;
import com.ejr.managekitchen.supplychain.stock.StockItemRepository;
import com.ejr.managekitchen.supplychain.stock.StockMovementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * F4 - Finances (lecture seule).
 * <ul>
 *   <li>Chiffre d'affaires : {@link OrderQueryService#revenueBetween} (domaine operations).</li>
 *   <li>Achats, matière consommée et pertes : mouvements de stock (F2), valorisés au prix de l'ingrédient
 *       figé au moment du mouvement.</li>
 *   <li>Rentabilité par plat : coût matière des fiches techniques (F3).</li>
 * </ul>
 * La matière est comptée à la COMMANDE (décrémentation du stock) alors que le chiffre d'affaires l'est à la
 * remise : sur une courte période, la marge peut donc être légèrement sous-estimée par les commandes en cours.
 */
@Service
@Transactional(readOnly = true)
public class FinanceService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final OrderQueryService orders;
    private final StockMovementRepository movements;
    private final StockItemRepository stockItems;
    private final DishService dishes;

    public FinanceService(OrderQueryService orders, StockMovementRepository movements,
                          StockItemRepository stockItems, DishService dishes) {
        this.orders = orders;
        this.movements = movements;
        this.stockItems = stockItems;
        this.dishes = dishes;
    }

    /** @param from début inclusif (défaut : 1er du mois) ; @param to fin incluse (défaut : aujourd'hui) */
    public FinanceSummaryResponse summary(LocalDate from, LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.withDayOfMonth(1);
        if (start.isAfter(end)) {
            throw new InvalidRequestException("La date de début doit précéder (ou égaler) la date de fin");
        }
        LocalDateTime startAt = start.atStartOfDay();
        LocalDateTime endAt = end.plusDays(1).atStartOfDay();   // borne exclusive

        BigDecimal revenue = money(orders.revenueBetween(startAt, endAt));
        BigDecimal purchases = money(movements.sumValue(MovementType.RECEPTION, startAt, endAt));
        BigDecimal consumed = money(movements.sumValue(MovementType.CONSOMMATION, startAt, endAt).negate());
        BigDecimal losses = money(movements.sumNegativeValue(MovementType.AJUSTEMENT, startAt, endAt).negate());
        BigDecimal grossMargin = revenue.subtract(consumed);

        return new FinanceSummaryResponse(start, end, revenue, purchases, consumed, losses,
                grossMargin, percent(grossMargin, revenue), grossMargin.subtract(losses),
                money(stockItems.totalValue()));
    }

    /** Plats actifs, du plus rentable (marge en euros par portion) au moins rentable. */
    public List<DishMarginResponse> dishMargins() {
        return dishes.findAll().stream()
                .filter(DishResponse::active)
                .map(d -> {
                    BigDecimal price = money(d.price());
                    BigDecimal cost = money(d.cost());
                    BigDecimal margin = price.subtract(cost);
                    return new DishMarginResponse(d.id(), d.name(), d.category(), price, cost, margin,
                            percent(margin, price), d.available());
                })
                .sorted(Comparator.comparing(DishMarginResponse::margin).reversed())
                .toList();
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    /** Part en % (1 décimale) ; null si la base est nulle. */
    private static BigDecimal percent(BigDecimal part, BigDecimal base) {
        if (base.signum() == 0) {
            return null;
        }
        return part.multiply(HUNDRED).divide(base, 1, RoundingMode.HALF_UP);
    }
}
