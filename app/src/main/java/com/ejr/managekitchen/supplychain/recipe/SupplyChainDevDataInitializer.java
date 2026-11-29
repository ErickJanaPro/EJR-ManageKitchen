package com.ejr.managekitchen.supplychain.recipe;

import com.ejr.managekitchen.supplychain.recipe.dto.DishRequest;
import com.ejr.managekitchen.supplychain.recipe.dto.RecipeLineRequest;
import com.ejr.managekitchen.supplychain.stock.StockService;
import com.ejr.managekitchen.supplychain.supplier.SupplierRepository;
import com.ejr.managekitchen.supplychain.supplier.SupplierService;
import com.ejr.managekitchen.supplychain.supplier.dto.IngredientRequest;
import com.ejr.managekitchen.supplychain.supplier.dto.SupplierRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Profil dev uniquement : crée un fournisseur, des ingrédients, du stock et 4 plats de démonstration
 * (mêmes noms que le simulateur) si aucun plat n'existe. Le Risotto est indisponible (pas de cèpes en stock).
 */
@Component
@Profile("dev")
public class SupplyChainDevDataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SupplyChainDevDataInitializer.class);
    private static final String SUPPLIER = "Grossiste Démo";

    private final DishRepository dishRepository;
    private final SupplierRepository supplierRepository;
    private final SupplierService supplierService;
    private final StockService stockService;
    private final DishService dishService;

    public SupplyChainDevDataInitializer(DishRepository dishRepository, SupplierRepository supplierRepository,
                                         SupplierService supplierService, StockService stockService,
                                         DishService dishService) {
        this.dishRepository = dishRepository;
        this.supplierRepository = supplierRepository;
        this.supplierService = supplierService;
        this.stockService = stockService;
        this.dishService = dishService;
    }

    @Override
    public void run(String... args) {
        if (dishRepository.count() > 0 || supplierRepository.existsByNameIgnoreCase(SUPPLIER)) {
            return;
        }
        Long supplier = supplierService.create(
                new SupplierRequest(SUPPLIER, "contact@grossiste.demo", null, null)).getId();

        Long pain = ingredient(supplier, "Pain burger", "pièce", "0.60", "50");
        Long galette = ingredient(supplier, "Galette végétale", "pièce", "1.80", "40");
        Long salade = ingredient(supplier, "Salade", "kg", "4.00", "10");
        Long tomate = ingredient(supplier, "Tomate", "kg", "2.50", "15");
        Long mascarpone = ingredient(supplier, "Mascarpone", "kg", "7.00", "5");
        Long biscuit = ingredient(supplier, "Biscuit cuillère", "kg", "6.00", "3");
        Long riz = ingredient(supplier, "Riz arborio", "kg", "3.50", "10");
        Long cepes = ingredient(supplier, "Cèpes", "kg", "30.00", "0");

        // L'ordre de création donne les ids 1 à 4 sur une base vide
        dish("Burger végétarien", "12.50", "Plat", EnumSet.of(DishAllergen.GLUTEN, DishAllergen.SOJA),
                EnumSet.of(DishDiet.VEGETARIEN, DishDiet.SANS_PORC),
                line(pain, "1"), line(galette, "1"), line(salade, "0.03"), line(tomate, "0.05"));
        dish("Salade de saison", "9.00", "Entrée", EnumSet.noneOf(DishAllergen.class),
                EnumSet.allOf(DishDiet.class), line(salade, "0.15"), line(tomate, "0.10"));
        dish("Tiramisu", "6.50", "Dessert",
                EnumSet.of(DishAllergen.GLUTEN, DishAllergen.LACTOSE, DishAllergen.OEUFS),
                EnumSet.of(DishDiet.VEGETARIEN, DishDiet.SANS_PORC), line(mascarpone, "0.08"), line(biscuit, "0.05"));
        dish("Risotto aux cèpes", "15.00", "Plat", EnumSet.of(DishAllergen.LACTOSE),
                EnumSet.of(DishDiet.VEGETARIEN, DishDiet.SANS_PORC), line(riz, "0.10"), line(cepes, "0.05"));
        log.info("Données de démonstration supply chain créées (fournisseur, ingrédients, stock, 4 plats)");
    }

    private Long ingredient(Long supplierId, String name, String unit, String price, String stock) {
        Long id = supplierService.addIngredient(supplierId,
                new IngredientRequest(name, unit, new BigDecimal(price))).getId();
        BigDecimal quantity = new BigDecimal(stock);
        if (quantity.signum() > 0) {
            stockService.receive(id, quantity, "Stock initial (démo)");
        }
        return id;
    }

    private static RecipeLineRequest line(Long ingredientId, String quantity) {
        return new RecipeLineRequest(ingredientId, new BigDecimal(quantity));
    }

    private void dish(String name, String price, String category, Set<DishAllergen> allergens,
                      Set<DishDiet> diets, RecipeLineRequest... lines) {
        dishService.create(new DishRequest(name, null, new BigDecimal(price), null, category, true,
                allergens, diets, List.of(lines)));
    }
}
