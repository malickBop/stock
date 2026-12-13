package sn.masae.gcm.api.security;

import org.springframework.stereotype.Component;
import sn.masae.gcm.common.exception.BusinessException;
import sn.masae.gcm.common.exception.ErrorCode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Protection contre les essais de mots de passe, compte par compte : après {@value #ECHECS_MAX} échecs
 * en 15 minutes, le compte est bloqué 15 minutes. Les agents qui partagent une même adresse IP
 * (réseau local, reverse proxy) ne se gênent donc pas entre eux.
 */
@Component
public class ProtectionConnexion {

    static final int ECHECS_MAX = 5;
    static final Duration FENETRE = Duration.ofMinutes(15);
    static final int COMPTES_SUIVIS_MAX = 10_000;

    private record Suivi(int echecs, Instant debut, Instant bloqueJusqua) {
        boolean bloque(Instant t) {
            return bloqueJusqua != null && t.isBefore(bloqueJusqua);
        }

        boolean expire(Instant t) {
            return bloqueJusqua != null ? !t.isBefore(bloqueJusqua) : !t.isBefore(debut.plus(FENETRE));
        }
    }

    private final Clock horloge;
    private final ConcurrentHashMap<String, Suivi> suivis = new ConcurrentHashMap<>();

    public ProtectionConnexion() {
        this(Clock.systemUTC());
    }

    ProtectionConnexion(Clock horloge) {
        this.horloge = horloge;
    }

    public void verifier(String login) {
        Instant t = horloge.instant();
        Suivi s = suivis.get(login);
        if (s != null && s.bloque(t)) {
            long minutes = Math.max(1, (Duration.between(t, s.bloqueJusqua()).toSeconds() + 59) / 60);
            throw new BusinessException(ErrorCode.TROP_DE_TENTATIVES,
                    "Trop d'échecs de connexion pour ce compte. Réessayez dans " + minutes + " minute(s) ou demandez à l'administrateur de vérifier le mot de passe.");
        }
    }

    public void echec(String login) {
        Instant t = horloge.instant();
        if (!suivis.containsKey(login) && suivis.size() >= COMPTES_SUIVIS_MAX) {
            suivis.entrySet().removeIf(e -> e.getValue().expire(t));
            if (suivis.size() >= COMPTES_SUIVIS_MAX) return;
        }
        suivis.compute(login, (k, s) -> {
            Suivi base = s == null || s.expire(t) ? new Suivi(0, t, null) : s;
            int n = base.echecs() + 1;
            return new Suivi(n, base.debut(), n >= ECHECS_MAX ? t.plus(FENETRE) : null);
        });
    }

    public void succes(String login) {
        suivis.remove(login);
    }
}
