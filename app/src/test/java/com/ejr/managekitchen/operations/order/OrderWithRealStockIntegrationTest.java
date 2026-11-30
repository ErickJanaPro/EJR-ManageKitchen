package com.ejr.managekitchen.operations.order;

import com.ejr.managekitchen.supplychain.recipe.DishService;
import com.ejr.managekitchen.supplychain.recipe.dto.DishRequest;
import com.ejr.managekitchen.supplychain.recipe.dto.RecipeLineRequest;
import com.ejr.managekitchen.supplychain.stock.StockService;
import com.ejr.managekitchen.supplychain.supplier.SupplierService;
import com.ejr.managekitchen.supplychain.supplier.dto.IngredientRequest;
import com.ejr.managekitchen.supplychain.supplier.dto.SupplierRequest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Intégration operations <-> supply chain (issue #10) : une commande passée par l'API
 * décrémente le VRAI stock (SupplyChainAdapter de Dev 1), ou est entièrement annulée.
 * Les données sont créées avec les services du domaine supply chain, comme dans SupplyChainAdapterTest.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.stubs.supplychain=false")
class OrderWithRealStockIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private SupplierService suppliers;
    @Autowired
    private StockService stock;
    @Autowired
    private DishService dishes;

    @Test
    void uneCommandeDecrementeLeStockSelonLaRecette() throws Exception {
        Long farine = ingredientAvecStock("2");
        Long plat = platUtilisant(new RecipeLineRequest(farine, new BigDecimal("0.3")));
        String client = inscrireClient();

        commander(client, plat, 2).andExpect(status().isCreated());

        // 2 portions x 0,3 kg = 0,6 kg retirés
        assertThat(stockDe(farine)).isEqualByComparingTo("1.4");
    }

    @Test
    void stockInsuffisantLaCommandeEstRefuseeEtRienNestRetire() throws Exception {
        Long abondant = ingredientAvecStock("5");
        Long rare = ingredientAvecStock("1");
        Long plat = platUtilisant(
                new RecipeLineRequest(abondant, new BigDecimal("1")),
                new RecipeLineRequest(rare, new BigDecimal("0.4")));
        String client = inscrireClient();

        // 3 portions : il faudrait 1,2 du rare alors qu'il n'y en a que 1
        commander(client, plat, 3).andExpect(status().isConflict());

        // Tout ou rien : même l'ingrédient abondant n'a pas bougé, et aucune commande n'existe
        assertThat(stockDe(abondant)).isEqualByComparingTo("5");
        assertThat(stockDe(rare)).isEqualByComparingTo("1");
        mvc.perform(get("/api/orders/me").header("Authorization", "Bearer " + client))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    // ---------- données (services du domaine supply chain) ----------

    private Long ingredientAvecStock(String quantite) {
        String suffixe = UUID.randomUUID().toString().substring(0, 8);
        Long fournisseur = suppliers.create(new SupplierRequest("Fournisseur " + suffixe, null, null, null)).getId();
        Long ingredient = suppliers.addIngredient(fournisseur,
                new IngredientRequest("Ingrédient " + suffixe, "kg", new BigDecimal("2.00"))).getId();
        stock.receive(ingredient, new BigDecimal(quantite), "test intégration commandes");
        return ingredient;
    }

    private Long platUtilisant(RecipeLineRequest... lignes) {
        return dishes.create(new DishRequest("Plat " + UUID.randomUUID().toString().substring(0, 8), null,
                new BigDecimal("10.00"), null, null, true, null, null, List.of(lignes))).id();
    }

    private BigDecimal stockDe(Long ingredient) {
        return stock.get(ingredient).getQuantity();
    }

    // ---------- API ----------

    private String inscrireClient() throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"client-%s@test.local","password":"motdepasse123","fullName":"Client Test"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    private ResultActions commander(String client, Long plat, int quantite) throws Exception {
        return mvc.perform(post("/api/orders")
                .header("Authorization", "Bearer " + client)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fulfillmentType":"RETRAIT","items":[{"dishId":%d,"quantity":%d}]}
                        """.formatted(plat, quantite)));
    }
}