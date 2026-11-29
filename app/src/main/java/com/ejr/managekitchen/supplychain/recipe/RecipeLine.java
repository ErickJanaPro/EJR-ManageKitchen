package com.ejr.managekitchen.supplychain.recipe;

import com.ejr.managekitchen.supplychain.supplier.Ingredient;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Une ligne de fiche technique : quantité d'un ingrédient pour une portion de plat. */
@Entity
@Table(name = "recipe_line")
public class RecipeLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dish_id", nullable = false)
    private Dish dish;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private Ingredient ingredient;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantity;

    protected RecipeLine() {
    }

    RecipeLine(Dish dish, Ingredient ingredient, BigDecimal quantity) {
        this.dish = dish;
        this.ingredient = ingredient;
        this.quantity = scaled(quantity);
    }

    public Long getId() { return id; }
    public Dish getDish() { return dish; }
    public Ingredient getIngredient() { return ingredient; }
    public BigDecimal getQuantity() { return quantity; }

    void setQuantity(BigDecimal quantity) {
        this.quantity = scaled(quantity);
    }

    /** Même échelle que la colonne (3 décimales) : la réponse de l'API est identique avant et après relecture en base. */
    private static BigDecimal scaled(BigDecimal quantity) {
        return quantity.setScale(3, RoundingMode.HALF_UP);
    }
}
