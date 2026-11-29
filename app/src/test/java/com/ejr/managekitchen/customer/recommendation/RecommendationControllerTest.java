package com.ejr.managekitchen.customer.recommendation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecommendationControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String registerClientAndGetToken(String fullName) throws Exception {
        String email = "reco-" + UUID.randomUUID() + "@ejr.local";
        MvcResult result = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "password123",
                                "fullName", fullName
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    @Test
    void accesRefuseSansJetonJwt() throws Exception {
        mvc.perform(get("/api/customer/recommendations"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void recommandeTousLesPlatsDisponiblesSansProfilConfigure() throws Exception {
        String token = registerClientAndGetToken("Client Sans Profil");

        mvc.perform(get("/api/customer/recommendations")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileConfigured").value(false))
                .andExpect(jsonPath("$.totalAvailableDishes").value(3))
                .andExpect(jsonPath("$.compatibleCount").value(3))
                .andExpect(jsonPath("$.excludedDishes.length()").value(0));
    }

    @Test
    void exclutLesPlatsContenantUnAllergeneDeclare() throws Exception {
        String token = registerClientAndGetToken("Client Sans Gluten");

        mvc.perform(put("/api/customer/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "dietType", "AUCUN",
                                "allergens", List.of("GLUTEN")
                        ))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/customer/recommendations")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileConfigured").value(true))
                .andExpect(jsonPath("$.excludedDishes[*].dishId", hasItem(1)))
                .andExpect(jsonPath("$.recommendations[*].dish.id", not(hasItem(1))));
    }

    @Test
    void exclutLesPlatsContenantUnIngredientEviteEnTexteLibre() throws Exception {
        String token = registerClientAndGetToken("Client Sans Cheddar");

        mvc.perform(put("/api/customer/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "dietType", "AUCUN",
                                "allergens", List.of(),
                                "dislikedIngredients", "Pas de cheddar"
                        ))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/customer/recommendations")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.excludedDishes[*].dishId", hasItem(1)))
                .andExpect(jsonPath("$.compatibleCount").value(greaterThan(0)));
    }
}