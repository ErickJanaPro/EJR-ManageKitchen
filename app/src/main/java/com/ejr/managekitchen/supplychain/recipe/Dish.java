package com.ejr.managekitchen.supplychain.recipe;

import com.ejr.managekitchen.supplychain.supplier.Ingredient;
import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Entity
@Table(name = "dish")
public class Dish {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150, unique = true)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "image_url")
    private String imageUrl;

    @Column(length = 50)
    private String category;

    /** Un plat désactivé reste en base (historique) mais n'est plus proposé. */
    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "dish_allergen", joinColumns = @JoinColumn(name = "dish_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "allergen", nullable = false, length = 40)
    @BatchSize(size = 50)
    private Set<DishAllergen> allergens = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "dish_diet", joinColumns = @JoinColumn(name = "dish_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "diet", nullable = false, length = 30)
    @BatchSize(size = 50)
    private Set<DishDiet> diets = new HashSet<>();

    @OneToMany(mappedBy = "dish", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<RecipeLine> lines = new ArrayList<>();

    protected Dish() {
    }

    public Dish(String name, String description, BigDecimal price, String imageUrl, String category,
                boolean active, Collection<DishAllergen> allergens, Collection<DishDiet> diets) {
        update(name, description, price, imageUrl, category, active, allergens, diets);
    }

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public void update(String name, String description, BigDecimal price, String imageUrl,
                       String category, boolean active, Collection<DishAllergen> allergens,
                       Collection<DishDiet> diets) {
        this.name = name;
        this.description = description;
        this.price = price;
        this.imageUrl = imageUrl;
        this.category = category;
        this.active = active;
        this.allergens.clear();
        if (allergens != null) {
            this.allergens.addAll(allergens);
        }
        this.diets.clear();
        if (diets != null) {
            this.diets.addAll(diets);
        }
    }

    /**
     * Aligne la fiche technique sur la liste demandée (clé = id d'ingrédient).
     * Les lignes existantes sont modifiées sur place (et non supprimées puis recréées) pour ne pas
     * violer la contrainte d'unicité (plat, ingrédient) au moment du flush.
     */
    public void syncLines(Map<Long, BigDecimal> wanted, Map<Long, Ingredient> ingredientsById) {
        lines.removeIf(l -> !wanted.containsKey(l.getIngredient().getId()));
        for (Map.Entry<Long, BigDecimal> e : wanted.entrySet()) {
            RecipeLine existing = lines.stream()
                    .filter(l -> l.getIngredient().getId().equals(e.getKey()))
                    .findFirst().orElse(null);
            if (existing != null) {
                existing.setQuantity(e.getValue());
            } else {
                lines.add(new RecipeLine(this, ingredientsById.get(e.getKey()), e.getValue()));
            }
        }
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public BigDecimal getPrice() { return price; }
    public String getImageUrl() { return imageUrl; }
    public String getCategory() { return category; }
    public boolean isActive() { return active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public Set<DishAllergen> getAllergens() { return Collections.unmodifiableSet(allergens); }
    public Set<DishDiet> getDiets() { return Collections.unmodifiableSet(diets); }
    public List<RecipeLine> getLines() { return Collections.unmodifiableList(lines); }
}
