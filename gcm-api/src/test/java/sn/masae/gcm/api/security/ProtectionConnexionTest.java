package sn.masae.gcm.api.security;

import org.junit.jupiter.api.Test;
import sn.masae.gcm.common.exception.BusinessException;
import sn.masae.gcm.common.exception.ErrorCode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProtectionConnexionTest {

    private Instant maintenant = Instant.parse("2026-12-14T08:00:00Z");
    private final ProtectionConnexion protection = new ProtectionConnexion(new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId z) { return this; }
        @Override public Instant instant() { return maintenant; }
    });

    private void echouer(String login, int fois) {
        for (int i = 0; i < fois; i++) protection.echec(login);
    }

    @Test
    void bloqueLeCompteApresCinqEchecsSansGenerLesAutres() {
        echouer("comptable", 4);
        assertThatCode(() -> protection.verifier("comptable")).doesNotThrowAnyException();
        protection.echec("comptable");
        assertThatThrownBy(() -> protection.verifier("comptable"))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> org.assertj.core.api.Assertions.assertThat(((BusinessException) e).getCode()).isEqualTo(ErrorCode.TROP_DE_TENTATIVES))
                .hasMessageContaining("15 minute(s)");
        assertThatCode(() -> protection.verifier("magasinier")).doesNotThrowAnyException();
    }

    @Test
    void debloqueApresQuinzeMinutes() {
        echouer("comptable", 5);
        maintenant = maintenant.plus(Duration.ofMinutes(14));
        assertThatThrownBy(() -> protection.verifier("comptable")).hasMessageContaining("1 minute(s)");
        maintenant = maintenant.plus(Duration.ofMinutes(1));
        assertThatCode(() -> protection.verifier("comptable")).doesNotThrowAnyException();
        protection.echec("comptable");
        assertThatCode(() -> protection.verifier("comptable")).doesNotThrowAnyException();
    }

    @Test
    void lesEchecsAnciensOuSuivisDUnSuccesNeComptentPlus() {
        echouer("comptable", 4);
        maintenant = maintenant.plus(Duration.ofMinutes(16));
        echouer("comptable", 4);
        assertThatCode(() -> protection.verifier("comptable")).doesNotThrowAnyException();
        protection.succes("comptable");
        echouer("comptable", 4);
        assertThatCode(() -> protection.verifier("comptable")).doesNotThrowAnyException();
    }
}
