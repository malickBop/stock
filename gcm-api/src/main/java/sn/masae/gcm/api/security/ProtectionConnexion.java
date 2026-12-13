package sn.masae.gcm.api.security;

import org.springframework.stereotype.Component;
import sn.masae.gcm.common.exception.BusinessException;
import sn.masae.gcm.common.exception.ErrorCode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Protection contre les essais de mots de passe, compte par compte : au-delà de {@value #ECHECS_MAX} tentatives
 * sans succès en 15 minutes, le compte est bloqué 15 minutes. Les agents qui partagent une même adresse IP
 * (réseau local, reverse proxy) ne se gênent donc pas entre eux. Seuls les comptes existants sont suivis.
 */
@Component
public class ProtectionConnexion {

    static final int ECHECS_MAX = 5;
    static final Duration FENETRE = Duration.ofMinutes(15);

    private record Suivi(int tentatives, Instant debut, Instant bloqueJusqua) {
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

    /**
     * Compte une tentative avant la vérification du mot de passe, de façon atomique : des tentatives simultanées
     * ne peuvent pas dépasser la limite. Une connexion réussie efface le compteur ({@link #succes}).
     */
    public void tentative(String login) {
        Instant t = horloge.instant();
        Suivi s = suivis.compute(login, (k, v) -> {
            if (v != null && v.bloque(t)) return v;
            Suivi base = v == null || v.expire(t) ? new Suivi(0, t, null) : v;
            int n = base.tentatives() + 1;
            return new Suivi(n, base.debut(), n > ECHECS_MAX ? t.plus(FENETRE) : null);
        });
        if (s.bloque(t)) {
            long minutes = Math.max(1, (Duration.between(t, s.bloqueJusqua()).toSeconds() + 59) / 60);
            throw new BusinessException(ErrorCode.TROP_DE_TENTATIVES,
                    "Trop d'échecs de connexion pour ce compte. Réessayez dans " + minutes + " minute(s) ou demandez à l'administrateur de vérifier le mot de passe.");
        }
    }

    public void succes(String login) {
        suivis.remove(login);
    }
}
