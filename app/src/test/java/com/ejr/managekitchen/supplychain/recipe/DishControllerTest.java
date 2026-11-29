package com.ejr.managekitchen.supplychain.recipe;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.stubs.supplychain=false")
@WithMockUser(roles = "ADMIN")
class DishControllerTest {

    @Autowired
    MockMvc mvc;

    private String idOf(String json) {
        return json.replaceAll("^\\{\"id\":(\\d+).*", "$1");
    }

    /** Crée un fournisseur + un ingrédient (2,50 EUR / kg) et renvoie l'id de l'ingrédient. */
    private String newIngredient(String supplier, String ingredient) throws Exception {
        String s = mvc.perform(post("/api/suppliers").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + supplier + "\"}")).andReturn().getResponse().getContentAsString();
        String i = mvc.perform(post("/api/suppliers/" + idOf(s) + "/ingredients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + ingredient + "\",\"unit\":\"kg\",\"unitPrice\":2.50}"))
                .andReturn().getResponse().getContentAsString();
        return idOf(i);
    }

    private void receive(String ingredientId, String quantity) throws Exception {
        mvc.perform(post("/api/stock/" + ingredientId + "/receive").contentType(MediaType.APPLICATION_JSON)
                .content("{\"quantity\":" + quantity + "}")).andExpect(status().isCreated());
    }

    private String dishBody(String name, String extra, String lines) {
        return "{\"name\":\"" + name + "\",\"price\":12.5," + extra + "\"lines\":[" + lines + "]}";
    }

    private String line(String ingredientId, String quantity) {
        return "{\"ingredientId\":" + ingredientId + ",\"quantity\":" + quantity + "}";
    }

    private String createDish(String body) throws Exception {
        return idOf(mvc.perform(post("/api/dishes").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void costAndAvailabilityFollowTheStock() throws Exception {
        String tomate = newIngredient("F3 Primeur A", "F3 Tomate A");
        String id = createDish(dishBody("F3 Salade A", "", line(tomate, "0.2")));

        mvc.perform(get("/api/dishes/" + id))
                .andExpect(jsonPath("$.cost").value(0.5))
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.lines[0].ingredientName").value("F3 Tomate A"));
        mvc.perform(get("/api/dishes/menu"))
                .andExpect(jsonPath("$[?(@.name=='F3 Salade A')]").isEmpty());

        receive(tomate, "1");
        mvc.perform(get("/api/dishes/" + id)).andExpect(jsonPath("$.available").value(true));
        mvc.perform(get("/api/dishes/menu"))
                .andExpect(jsonPath("$[?(@.name=='F3 Salade A')]").isNotEmpty());
    }

    @Test
    void inactiveDishIsNeverOnTheMenu() throws Exception {
        String tomate = newIngredient("F3 Primeur B", "F3 Tomate B");
        receive(tomate, "5");
        createDish(dishBody("F3 Salade B", "\"active\":false,", line(tomate, "0.1")));
        mvc.perform(get("/api/dishes/menu"))
                .andExpect(jsonPath("$[?(@.name=='F3 Salade B')]").isEmpty());
    }

    @Test
    void allergensAndDietsAreStored() throws Exception {
        String farine = newIngredient("F3 Moulin", "F3 Farine");
        String id = createDish(dishBody("F3 Tarte",
                "\"allergens\":[\"LACTOSE\",\"GLUTEN\"],\"diets\":[\"VEGETARIEN\"],", line(farine, "0.3")));
        mvc.perform(get("/api/dishes/" + id))
                .andExpect(jsonPath("$.allergens[0]").value("GLUTEN"))
                .andExpect(jsonPath("$.allergens[1]").value("LACTOSE"))
                .andExpect(jsonPath("$.diets[0]").value("VEGETARIEN"));

        mvc.perform(post("/api/dishes").contentType(MediaType.APPLICATION_JSON)
                        .content(dishBody("F3 Tarte 2", "\"allergens\":[\"INCONNU\"],", line(farine, "0.3"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {
        String sel = newIngredient("F3 Salines", "F3 Sel");
        mvc.perform(post("/api/dishes").contentType(MediaType.APPLICATION_JSON)
                .content(dishBody("", "", line(sel, "1")))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/dishes").contentType(MediaType.APPLICATION_JSON)
                .content(dishBody("F3 Plat négatif", "", line(sel, "-1")))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/dishes").contentType(MediaType.APPLICATION_JSON)
                .content(dishBody("F3 Plat fantôme", "", line("999999", "1")))).andExpect(status().isNotFound());
        mvc.perform(post("/api/dishes").contentType(MediaType.APPLICATION_JSON)
                        .content(dishBody("F3 Plat double", "", line(sel, "1") + "," + line(sel, "2"))))
                .andExpect(status().isConflict());
    }

    @Test
    void duplicateNameReturns409() throws Exception {
        String sel = newIngredient("F3 Salines 2", "F3 Sel 2");
        createDish(dishBody("F3 Doublon", "", line(sel, "1")));
        mvc.perform(post("/api/dishes").contentType(MediaType.APPLICATION_JSON)
                .content(dishBody("f3 doublon", "", line(sel, "1")))).andExpect(status().isConflict());
    }

    @Test
    void updateReplacesTheRecipeInPlace() throws Exception {
        String a = newIngredient("F3 Fournisseur U", "F3 Ingrédient UA");
        String b = newIngredient("F3 Fournisseur U2", "F3 Ingrédient UB");
        String c = newIngredient("F3 Fournisseur U3", "F3 Ingrédient UC");
        String id = createDish(dishBody("F3 Plat modifiable", "", line(a, "1") + "," + line(b, "2")));

        // A change de quantité, B disparaît, C apparaît
        mvc.perform(put("/api/dishes/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(dishBody("F3 Plat modifié", "", line(a, "3") + "," + line(c, "0.5"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("F3 Plat modifié"))
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[?(@.ingredientName=='F3 Ingrédient UA')].quantity").value(3.0))
                .andExpect(jsonPath("$.lines[?(@.ingredientName=='F3 Ingrédient UB')]").isEmpty())
                .andExpect(jsonPath("$.lines[?(@.ingredientName=='F3 Ingrédient UC')]").isNotEmpty());
    }

    @Test
    void deleteThenNotFound() throws Exception {
        String sel = newIngredient("F3 Salines 3", "F3 Sel 3");
        String id = createDish(dishBody("F3 Plat éphémère", "", line(sel, "1")));
        mvc.perform(delete("/api/dishes/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/dishes/" + id)).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void clientCannotAccessDishes() throws Exception {
        mvc.perform(get("/api/dishes")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUISINIER")
    void cookCanReadButNotWrite() throws Exception {
        mvc.perform(get("/api/dishes")).andExpect(status().isOk());
        mvc.perform(post("/api/dishes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"X\",\"price\":1,\"lines\":[]}")).andExpect(status().isForbidden());
    }
}
