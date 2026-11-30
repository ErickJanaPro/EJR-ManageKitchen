package com.ejr.managekitchen.operations.user;

import com.ejr.managekitchen.common.security.JwtService;
import com.ejr.managekitchen.common.security.Role;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** F5 : gestion des comptes par l'administrateur (issue #9). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserAdminIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void ladminCreeUnCuisinierQuiPeutSeConnecter() throws Exception {
        String email = "chef-" + UUID.randomUUID() + "@test.local";
        creerCompte(adminToken(), email, "CUISINIER")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUISINIER"));

        connexion(email).andExpect(status().isOk());
    }

    @Test
    void unEmailDejaUtiliseEstRefuse() throws Exception {
        String admin = adminToken();
        String email = "doublon-" + UUID.randomUUID() + "@test.local";
        creerCompte(admin, email, "CUISINIER").andExpect(status().isCreated());

        creerCompte(admin, email, "CUISINIER").andExpect(status().isConflict());
    }

    @Test
    void unCompteDesactiveNePeutPlusSeConnecter() throws Exception {
        String admin = adminToken();
        String email = "parti-" + UUID.randomUUID() + "@test.local";
        String reponse = creerCompte(admin, email, "CUISINIER")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(reponse, "$.id");

        mvc.perform(delete("/api/users/" + id).header("Authorization", "Bearer " + admin))
                .andExpect(status().isNoContent());

        connexion(email).andExpect(status().isUnauthorized());
    }

    @Test
    void unCuisinierNePeutPasCreerDeCompte() throws Exception {
        User chef = userRepository.save(new User("chef-" + UUID.randomUUID() + "@test.local",
                passwordEncoder.encode("motdepasse123"), "Chef", Role.CUISINIER));
        String chefToken = jwtService.generate(chef.toAuthenticatedUser());

        creerCompte(chefToken, "x-" + UUID.randomUUID() + "@test.local", "ADMIN")
                .andExpect(status().isForbidden());
    }

    // ---------- utilitaires ----------

    private String adminToken() {
        User admin = userRepository.save(new User("admin-" + UUID.randomUUID() + "@test.local",
                passwordEncoder.encode("motdepasse123"), "Admin", Role.ADMIN));
        return jwtService.generate(admin.toAuthenticatedUser());
    }

    private ResultActions creerCompte(String token, String email, String role) throws Exception {
        return mvc.perform(post("/api/users")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"motdepasse123","fullName":"Compte Test","role":"%s"}
                        """.formatted(email, role)));
    }

    private ResultActions connexion(String email) throws Exception {
        return mvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"motdepasse123"}
                        """.formatted(email)));
    }
}