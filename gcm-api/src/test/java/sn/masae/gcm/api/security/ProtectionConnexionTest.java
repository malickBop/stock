package sn.masae.gcm.api.security;

import org.junit.jupiter.api.Test;
import sn.masae.gcm.common.exception.BusinessException;
import sn.masae.gcm.common.exception.ErrorCode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProtectionConnexionTest {

    private Instant maintenant = Instant.parse("2026-12-14T08:00:00Z");
    private final ProtectionConnexion protection = new ProtectionConnexion(new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId z) { return this; }
        @Override public Instant instant() { return maintenant; }
    });

    private void tenter(String login, int fois) {
        for (int i = 0; i < fois; i++) protection.tentative(login);
    }

    @Test
    void bloqueLeCompteApresCinqEchecsSansGenerLesAutres() {
        tenter("comptable", 5);
        assertThatThrownBy(() -> protection.tentative("comptable"))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ErrorCode.TROP_DE_TENTATIVES))
                .hasMessageContaining("15 minute(s)");
        assertThatCode(() -> protection.tentative("magasinier")).doesNotThrowAnyException();
    }

    @Test
    void lesTentativesRefuseesNeProlongentPasLeBlocage() {
        tenter("comptable", 5);
        assertThatThrownBy(() -> protection.tentative("comptable")).isInstanceOf(BusinessException.class);
        maintenant = maintenant.plus(Duration.ofMinutes(14));
        assertThatThrownBy(() -> protection.tentative("comptable")).hasMessageContaining("1 minute(s)");
        maintenant = maintenant.plus(Duration.ofMinutes(1));
        assertThatCode(() -> tenter("comptable", 5)).doesNotThrowAnyException();
    }

    @Test
    void lesEchecsAnciensOuSuivisDUnSuccesNeComptentPlus() {
        tenter("comptable", 4);
        maintenant = maintenant.plus(Duration.ofMinutes(16));
        tenter("comptable", 4);
        protection.succes("comptable");
        assertThatCode(() -> tenter("comptable", 5)).doesNotThrowAnyException();
    }
}
