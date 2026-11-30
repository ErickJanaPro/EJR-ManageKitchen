package com.ejr.managekitchen.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le secret JWT de développement (public) est refusé hors profil dev/test. */
class JwtServiceTest {

    private static final String DEV_SECRET = "dev-only-secret-ejr-managekitchen-change-me-0123456789";
    private static final String REAL_SECRET = "un-vrai-secret-de-production-tres-long-0123456789";

    @Test
    void secretDeDeveloppementRefuseEnProduction() {
        assertThatThrownBy(() -> new JwtService(new JwtProperties(DEV_SECRET, 120), environnement("prod")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void secretDeDeveloppementAccepteEnDev() {
        assertThatCode(() -> new JwtService(new JwtProperties(DEV_SECRET, 120), environnement("dev")))
                .doesNotThrowAnyException();
    }

    @Test
    void vraiSecretAccepteEnProduction() {
        assertThatCode(() -> new JwtService(new JwtProperties(REAL_SECRET, 120), environnement("prod")))
                .doesNotThrowAnyException();
    }

    private static MockEnvironment environnement(String profil) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profil);
        return env;
    }
}