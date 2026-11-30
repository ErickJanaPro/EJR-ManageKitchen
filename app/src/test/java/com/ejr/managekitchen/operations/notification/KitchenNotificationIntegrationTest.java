package com.ejr.managekitchen.operations.notification;

import com.ejr.managekitchen.common.security.JwtService;
import com.ejr.managekitchen.common.security.Role;
import com.ejr.managekitchen.operations.user.User;
import com.ejr.managekitchen.operations.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** F7 : notifications de la cuisine et protection des notifications (issue #12). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class KitchenNotificationIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void chaqueCuisinierActifEstNotifieDUneNouvelleCommande() throws Exception {
        String chef1 = tokenDe(compte(Role.CUISINIER, true));
        String chef2 = tokenDe(compte(Role.CUISINIER, true));
        User inactif = compte(Role.CUISINIER, false);

        Integer commande = commander(tokenDe(compte(Role.CLIENT, true)));

        assertThat(commandesNotifiees(chef1)).contains(commande);
        assertThat(commandesNotifiees(chef2)).contains(commande);
        assertThat(commandesNotifiees(tokenDe(inactif))).doesNotContain(commande);
    }

    @Test
    void onNePeutPasMarquerCommeLueLaNotificationDUnAutre() throws Exception {
        String chef = tokenDe(compte(Role.CUISINIER, true));
        Integer commande = commander(tokenDe(compte(Role.CLIENT, true)));
        String notifications = mvc.perform(get("/api/notifications/me").header("Authorization", "Bearer " + chef))
                .andReturn().getResponse().getContentAsString();
        Integer notificationId = JsonPath.read(notifications,
                "$[?(@.orderId == " + commande + ")].id", List.class).isEmpty() ? null
                : ((List<Integer>) JsonPath.read(notifications, "$[?(@.orderId == " + commande + ")].id")).get(0);

        String autre = tokenDe(compte(Role.CUISINIER, true));
        mvc.perform(patch("/api/notifications/" + notificationId + "/read").header("Authorization", "Bearer " + autre))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/notifications/" + notificationId + "/read").header("Authorization", "Bearer " + chef))
                .andExpect(status().isOk());
    }

    // ---------- utilitaires ----------

    private User compte(Role role, boolean actif) {
        User user = new User(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@test.local",
                passwordEncoder.encode("motdepasse123"), "Test " + role, role);
        user.setEnabled(actif);
        return userRepository.save(user);
    }

    private String tokenDe(User user) {
        return jwtService.generate(user.toAuthenticatedUser());
    }

    private Integer commander(String clientToken) throws Exception {
        String reponse = mvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fulfillmentType":"RETRAIT","items":[{"dishId":1,"quantity":1}]}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.id");
    }

    private List<Integer> commandesNotifiees(String token) throws Exception {
        String reponse = mvc.perform(get("/api/notifications/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$[?(@.type == 'ORDER_RECEIVED')].orderId");
    }
}