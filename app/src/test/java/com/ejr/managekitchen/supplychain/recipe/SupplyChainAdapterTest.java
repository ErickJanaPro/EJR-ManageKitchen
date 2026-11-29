package com.ejr.managekitchen.supplychain.recipe;

import com.ejr.managekitchen.operations.order.port.InsufficientStockException;
import com.ejr.managekitchen.operations.order.port.MenuCatalogPort;
import com.ejr.managekitchen.operations.order.port.OrderLine;
import com.ejr.managekitchen.operations.order.port.StockPort;
import com.ejr.managekitchen.supplychain.recipe.dto.DishRequest;
import com.ejr.managekitchen.supplychain.recipe.dto.RecipeLineRequest;
import com.ejr.managekitchen.supplychain.stock.StockService;
import com.ejr.managekitchen.supplychain.supplier.SupplierService;
import com.ejr.managekitchen.supplychain.supplier.dto.IngredientRequest;
import com.ejr.managekitchen.supplychain.supplier.dto.SupplierRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Contrats avec le domaine operations : MenuCatalogPort et StockPort (voir doc/CONTRATS_OPERATIONS.md). */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "app.stubs.supplychain=false")
class SupplyChainAdapterTest {

    @Autowired MenuCatalogPort menuCatalog;
    @Autowired StockPort stockPort;
    @Autowired SupplierService suppliers;
    @Autowired StockService stock;
    @Autowired DishService dishes;
    @Autowired TransactionTemplate tx;

    private Long ingredient(String supplier, String name, String quantity) {
        Long supplierId = suppliers.create(new SupplierRequest(supplier, null, null, null)).getId();
        Long id = suppliers.addIngredient(supplierId, new IngredientRequest(name, "kg", new BigDecimal("2.00"))).getId();
        if (new BigDecimal(quantity).signum() > 0) {
            stock.receive(id, new BigDecimal(quantity), "test");
        }
        return id;
    }

    private Long dish(String name, RecipeLineRequest... lines) {
        return dishes.create(new DishRequest(name, null, new BigDecimal("10.00"), null, null, true,
                null, null, List.of(lines))).id();
    }

    private static RecipeLineRequest line(Long ingredientId, String quantity) {
        return new RecipeLineRequest(ingredientId, new BigDecimal(quantity));
    }

    private BigDecimal stockOf(Long ingredientId) {
        return stock.get(ingredientId).getQuantity();
    }

    @Test
    void realAdapterReplacesTheStub() {
        assertThat(menuCatalog).isInstanceOf(SupplyChainAdapter.class);
        assertThat(stockPort).isInstanceOf(SupplyChainAdapter.class);
    }

    @Test
    void findDishExposesPriceAndAvailability() {
        Long ingredient = ingredient("Adapter F1", "Adapter Ing 1", "1");
        Long possible = dish("Adapter Plat possible", line(ingredient, "0.5"));
        Long impossible = dish("Adapter Plat impossible", line(ingredient, "5"));

        var ok = menuCatalog.findDish(possible).orElseThrow();
        assertThat(ok.name()).isEqualTo("Adapter Plat possible");
        assertThat(ok.price()).isEqualByComparingTo("10.00");
        assertThat(ok.available()).isTrue();
        assertThat(menuCatalog.findDish(impossible).orElseThrow().available()).isFalse();
        assertThat(menuCatalog.findDish(999_999L)).isEmpty();
    }

    @Test
    void consumeDecrementsEachIngredientAndMergesRepeatedDishes() {
        Long farine = ingredient("Adapter F2", "Adapter Farine", "10");
        Long oeuf = ingredient("Adapter F3", "Adapter Oeuf", "10");
        Long gateau = dish("Adapter Gâteau", line(farine, "0.5"), line(oeuf, "0.1"));

        // 2 + 1 portions du même plat sur deux lignes : 3 x (0.5 ; 0.1)
        tx.executeWithoutResult(s ->
                stockPort.consumeIngredientsFor(List.of(new OrderLine(gateau, 2), new OrderLine(gateau, 1))));

        assertThat(stockOf(farine)).isEqualByComparingTo("8.5");
        assertThat(stockOf(oeuf)).isEqualByComparingTo("9.7");
    }

    @Test
    void insufficientStockRollsBackEverythingInTheOrderTransaction() {
        Long abondant = ingredient("Adapter F4", "Adapter Abondant", "10");   // id plus petit : consommé en premier
        Long rare = ingredient("Adapter F5", "Adapter Rare", "1");
        Long plat = dish("Adapter Plat rare", line(abondant, "1"), line(rare, "0.6"));

        // 2 portions : 2 kg d'abondant (ok) puis 1.2 kg de rare (insuffisant) -> tout est annulé
        assertThatThrownBy(() -> tx.executeWithoutResult(s ->
                stockPort.consumeIngredientsFor(List.of(new OrderLine(plat, 2)))))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("Adapter Rare");

        assertThat(stockOf(abondant)).isEqualByComparingTo("10");
        assertThat(stockOf(rare)).isEqualByComparingTo("1");
    }
}
